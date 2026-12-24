package com.hatchandsoar.cloudsea;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The clouds are not a place to stay. Within a few blocks above them nothing
 * can be placed, and a player who stands or swims there is carried back.
 * Flying is always allowed. Items and experience that land on the clouds
 * return to a player nearby.
 */
public final class CloudZone {
    /** Height of the zone above the clouds, in blocks. */
    private static final int HEIGHT = 3;
    /** How far away, sideways, a player may be to get an item back. Height does not matter. */
    private static final double RETURN_DISTANCE = 64;

    private CloudZone() {
    }

    /** True within {@link #HEIGHT} blocks above a cloud block. */
    static boolean contains(LevelReader level, BlockPos pos) {
        if (pos.getY() > CloudFloorFeature.TOP_Y + HEIGHT || pos.getY() <= CloudFloorFeature.BOTTOM_Y) {
            return false;
        }
        for (int below = 1; below <= HEIGHT; below++) {
            if (level.getBlockState(pos.below(below)).is(CloudSea.CLOUD.get())) {
                return true;
            }
        }
        return false;
    }

    /** Also used for buckets, which do not fire the block place event. */
    public static boolean mayPlace(LevelReader level, BlockPos pos, Entity placer) {
        return placer instanceof Player player && player.isCreative() || !contains(level, pos);
    }

    /** Tells the player why, and corrects the item count the client already lowered. */
    public static void refuse(Entity placer) {
        if (placer instanceof ServerPlayer player) {
            player.displayClientMessage(Component.literal("You cannot build this close to the clouds."), true);
            player.containerMenu.sendAllDataToRemote();
        }
    }

    static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        boolean allowed = mayPlace(event.getLevel(), event.getPos(), event.getEntity());
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (BlockSnapshot block : multi.getReplacedBlockSnapshots()) {
                allowed &= mayPlace(event.getLevel(), block.getPos(), event.getEntity());
            }
        }
        if (!allowed) {
            event.setCanceled(true);
            refuse(event.getEntity());
        }
    }

    /** Standing on sand that fell down, sitting in a boat or swimming in water from an island. */
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Entity vehicle = player.getRootVehicle();
            if ((vehicle.onGround() || vehicle.isInFluidType()) && contains(player.level(), vehicle.blockPosition())) {
                CloudBlock.carryBack(player);
            }
        }
    }

    /** Sends an item or experience orb that lies on the clouds to its owner or the nearest player. */
    static void returnToPlayer(Entity entity) {
        if (!(entity instanceof ItemEntity || entity instanceof ExperienceOrb)
                || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        // On the next task run, not in the middle of the movement code.
        level.getServer().tell(new TickTask(level.getServer().getTickCount(), () -> {
            ServerPlayer player = entity.isAlive() ? receiver(level, entity) : null;
            if (player != null) {
                entity.setDeltaMovement(Vec3.ZERO);
                entity.resetFallDistance();
                entity.teleportTo(player.getX(), player.getY() + 0.25, player.getZ());
                if (entity instanceof ItemEntity item) {
                    item.setNoPickUpDelay();
                }
            }
        }));
    }

    private static ServerPlayer receiver(ServerLevel level, Entity entity) {
        if (entity instanceof ItemEntity item && item.getOwner() instanceof ServerPlayer owner
                && owner.level() == level && canReceive(owner, entity)) {
            return owner;
        }
        ServerPlayer nearest = null;
        for (ServerPlayer player : level.players()) {
            if (canReceive(player, entity) && (nearest == null
                    || sidewaysDistanceSqr(player, entity) < sidewaysDistanceSqr(nearest, entity))) {
                nearest = player;
            }
        }
        return nearest;
    }

    private static boolean canReceive(ServerPlayer player, Entity entity) {
        return player.isAlive() && !player.isSpectator()
                && sidewaysDistanceSqr(player, entity) <= RETURN_DISTANCE * RETURN_DISTANCE;
    }

    private static double sidewaysDistanceSqr(Entity a, Entity b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}
