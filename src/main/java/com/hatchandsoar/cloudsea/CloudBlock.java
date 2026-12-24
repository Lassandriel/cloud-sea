package com.hatchandsoar.cloudsea;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.phys.Vec3;

/**
 * Cloud floor block. Landing on it never hurts. A player in survival or
 * adventure mode who lands or walks on it is sent back to their bed, or to the
 * world spawn when there is no usable bed. If the world spawn itself lies on
 * the clouds (the game picks it before it knows about islands), the nearest
 * island spot becomes the new world spawn.
 */
public class CloudBlock extends Block {
    /** How far, in chunks, to look for an island in chunks that are already loaded. */
    private static final int ISLAND_SEARCH_CHUNKS = 16;
    /**
     * How far, in chunks, to look in the terrain noise when no loaded chunk has
     * an island. That needs no generated chunks, only the hits are generated.
     */
    private static final int TERRAIN_SEARCH_CHUNKS = 48;
    /** Only every second chunk is looked at, islands are larger than that. */
    private static final int TERRAIN_SEARCH_STEP = 2;
    /** Generating a chunk holds up the server, so give up after this many. */
    private static final int MAX_GENERATED_CHUNKS = 8;
    /** Ticks after which a queued trip counts as lost and may be queued again. */
    private static final int PENDING_TIMEOUT_TICKS = 40;
    /** Sample columns per chunk when looking for an island. */
    private static final int[][] SAMPLES = {{8, 8}, {4, 4}, {12, 12}, {4, 12}, {12, 4}};

    /**
     * Players already queued for the trip back (with the server tick it was
     * queued at), so it happens only once. The tick lets a stale entry expire
     * when the queued task never ran, e.g. because the world was closed.
     */
    private static final Map<UUID, Integer> PENDING = new ConcurrentHashMap<>();

    public CloudBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        // Soft landing for everything: no fall damage.
        entity.resetFallDistance();
        carryBackWithRiders(entity);
        CloudZone.returnToPlayer(entity);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        carryBackWithRiders(entity);
        // Nobody was near when it landed: look again about once a second.
        if (entity.tickCount % 20 < 4) {
            CloudZone.returnToPlayer(entity);
        }
        super.stepOn(level, pos, state, entity);
    }

    /** Only the mount or boat touches the clouds, not the player on it. */
    private static void carryBackWithRiders(Entity entity) {
        if (!entity.level().isClientSide()) {
            entity.getSelfAndPassengers().forEach(CloudBlock::carryBack);
        }
    }

    static void carryBack(Entity entity) {
        if (!(entity instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) {
            return;
        }
        MinecraftServer server = player.server;
        int now = server.getTickCount();
        Integer queued = PENDING.get(player.getUUID());
        if (queued != null && Math.abs(now - queued) < PENDING_TIMEOUT_TICKS) {
            return;
        }
        PENDING.put(player.getUUID(), now);
        // Teleport on the next task run, not in the middle of the movement code.
        server.tell(new TickTask(server.getTickCount(), () -> {
            PENDING.remove(player.getUUID());
            if (player.isAlive() && !player.hasDisconnected()) {
                sendHome(player);
            }
        }));
    }

    private static void sendHome(ServerPlayer player) {
        MinecraftServer server = player.server;
        ServerLevel level = server.getLevel(player.getRespawnDimension());
        BlockPos respawn = player.getRespawnPosition();
        Vec3 target = null;
        float yaw = player.getYRot();

        if (level != null && respawn != null) {
            BlockState state = level.getBlockState(respawn);
            if (state.getBlock() instanceof BedBlock && BedBlock.canSetSpawn(level)) {
                target = BedBlock.findStandUpPosition(EntityType.PLAYER, level, respawn,
                        state.getValue(BedBlock.FACING), player.getRespawnAngle()).orElse(null);
            } else if (player.isRespawnForced()) {
                BlockPos landing = landingBelow(level, respawn);
                target = landing != null ? Vec3.atBottomCenterOf(landing) : null;
            }
            yaw = player.getRespawnAngle();
        }
        if (target == null && player.serverLevel() != server.overworld()) {
            // Own dimension without a set respawn point (e.g. an FTB Team Bases
            // island world): stay in that world, on the nearest island.
            level = player.serverLevel();
            BlockPos island = findIslandNear(level, player.getBlockX() >> 4, player.getBlockZ() >> 4);
            target = island != null ? Vec3.atBottomCenterOf(island)
                    : new Vec3(player.getX(), 280, player.getZ());
        }
        if (target == null) {
            level = server.overworld();
            target = safeWorldSpawn(level);
            yaw = level.getSharedSpawnAngle();
        }

        // A mount or boat comes along, otherwise it would be lost on the clouds.
        Entity mount = player.getRootVehicle();
        boolean takeMount = mount != player && mount.getControllingPassenger() == player && mount.level() == level;

        player.stopFallFlying();
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.teleportTo(level, target.x, target.y, target.z, yaw, player.getXRot());
        player.resetFallDistance();
        if (takeMount) {
            mount.setDeltaMovement(Vec3.ZERO);
            mount.teleportTo(target.x, target.y, target.z);
            mount.resetFallDistance();
        }
        player.displayClientMessage(Component.literal("The clouds carry you back up."), true);
    }

    /** The world spawn, moved to the nearest island first if it lies on the clouds. */
    private static Vec3 safeWorldSpawn(ServerLevel level) {
        BlockPos spawn = level.getSharedSpawnPos();
        if (isSafe(level, spawn)) {
            return Vec3.atBottomCenterOf(spawn);
        }
        BlockPos island = findIslandNear(level, spawn.getX() >> 4, spawn.getZ() >> 4);
        if (island != null) {
            level.setDefaultSpawnPos(island, level.getSharedSpawnAngle());
            return Vec3.atBottomCenterOf(island);
        }
        // No island anywhere near: drop the player high above, they can fly.
        return new Vec3(spawn.getX() + 0.5, 200, spawn.getZ() + 0.5);
    }

    /**
     * Nearest standing spot on an island, searching chunk rings outwards:
     * first the chunks that are already loaded, then the terrain noise.
     */
    private static BlockPos findIslandNear(ServerLevel level, int centerX, int centerZ) {
        for (int r = 0; r <= ISLAND_SEARCH_CHUNKS; r++) {
            for (ChunkPos chunk : ring(centerX, centerZ, r, 1)) {
                BlockPos spot = level.hasChunk(chunk.x, chunk.z) ? safeSpot(level, chunk) : null;
                if (spot != null) {
                    return spot;
                }
            }
        }
        int generated = 0;
        for (int r = 0; r <= TERRAIN_SEARCH_CHUNKS && generated < MAX_GENERATED_CHUNKS; r += TERRAIN_SEARCH_STEP) {
            for (ChunkPos chunk : ring(centerX, centerZ, r, TERRAIN_SEARCH_STEP)) {
                if (generated < MAX_GENERATED_CHUNKS && !level.hasChunk(chunk.x, chunk.z) && isDryLand(level, chunk)) {
                    generated++;
                    level.getChunk(chunk.x, chunk.z);
                    BlockPos spot = safeSpot(level, chunk);
                    if (spot != null) {
                        return spot;
                    }
                }
            }
        }
        return null;
    }

    private static List<ChunkPos> ring(int centerX, int centerZ, int radius, int step) {
        List<ChunkPos> chunks = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx += step) {
            for (int dz = -radius; dz <= radius; dz += step) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) == radius) {
                    chunks.add(new ChunkPos(centerX + dx, centerZ + dz));
                }
            }
        }
        return chunks;
    }

    /** Looks at the terrain noise only, the chunk does not have to exist yet. */
    private static boolean isDryLand(ServerLevel level, ChunkPos chunk) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState random = level.getChunkSource().randomState();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        int surface = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
        return surface > CloudFloorFeature.TOP_Y
                && surface == generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
    }

    private static BlockPos safeSpot(ServerLevel level, ChunkPos chunk) {
        for (int[] s : SAMPLES) {
            int x = chunk.getMinBlockX() + s[0];
            int z = chunk.getMinBlockZ() + s[1];
            BlockPos feet = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (isSafe(level, feet)) {
                return feet;
            }
        }
        return null;
    }

    /**
     * Where a fall from here ends, so that nobody is dropped from a high respawn
     * point. Null when that would be the clouds again, or nothing at all.
     */
    private static BlockPos landingBelow(ServerLevel level, BlockPos pos) {
        for (int y = pos.getY() - 1; y >= CloudFloorFeature.BOTTOM_Y; y--) {
            BlockState state = level.getBlockState(pos.atY(y));
            if (!state.isAir()) {
                return state.is(CloudSea.CLOUD.get()) ? null : pos.atY(y + 1);
            }
        }
        return null;
    }

    /** Solid ground that is not cloud, no fluid, and room for a player. */
    private static boolean isSafe(ServerLevel level, BlockPos feet) {
        if (feet.getY() <= CloudFloorFeature.TOP_Y) {
            return false;
        }
        BlockPos groundPos = feet.below();
        BlockState ground = level.getBlockState(groundPos);
        return !ground.is(CloudSea.CLOUD.get())
                && ground.isFaceSturdy(level, groundPos, Direction.UP)
                && level.getFluidState(feet).isEmpty()
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }
}
