package com.hatchandsoar.cloudsea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * A sea of clouds below the floating islands. The cloud block cannot be
 * broken, nothing spawns on it, and a player who touches it is carried back
 * to their spawn point. The floor is placed by {@link CloudFloorFeature},
 * which a NeoForge biome modifier in the jar's data folder adds to every
 * biome in the tag cloud_sea:has_cloud_floor as the last decoration step.
 */
@Mod(CloudSea.MOD_ID)
public final class CloudSea {
    public static final String MOD_ID = "cloud_sea";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);

    public static final DeferredBlock<CloudBlock> CLOUD = BLOCKS.registerBlock(
            "cloud",
            CloudBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SNOW)
                    .strength(-1.0F, 3600000.0F)
                    .noLootTable()
                    .sound(SoundType.WOOL)
                    .isValidSpawn((state, level, pos, type) -> false)
                    .pushReaction(PushReaction.BLOCK));

    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, MOD_ID);

    public static final DeferredHolder<Feature<?>, Feature<NoneFeatureConfiguration>> CLOUD_FLOOR =
            FEATURES.register("cloud_floor", CloudFloorFeature::new);

    public CloudSea(IEventBus modBus) {
        BLOCKS.register(modBus);
        FEATURES.register(modBus);
        NeoForge.EVENT_BUS.addListener(CloudSea::keepMobsOffClouds);
        NeoForge.EVENT_BUS.addListener(CloudZone::onBlockPlaced);
        NeoForge.EVENT_BUS.addListener(CloudZone::onPlayerTick);
    }

    /**
     * isValidSpawn on the block only stops mobs that have a spawn placement
     * registered. Mobs without one (seen with modded chickens) may appear
     * anywhere, even in mid-air. So a natural spawn is also refused when the
     * first thing below the position is the cloud floor, and in the empty space
     * under the clouds, where the mob would only fall out of the world.
     */
    private static void keepMobsOffClouds(MobSpawnEvent.SpawnPlacementCheck event) {
        MobSpawnType type = event.getSpawnType();
        if ((type == MobSpawnType.NATURAL || type == MobSpawnType.CHUNK_GENERATION)
                && isAboveOrBelowClouds(event.getLevel(), event.getPos())) {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    private static boolean isAboveOrBelowClouds(LevelReader level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        while (cursor.getY() > level.getMinBuildHeight()) {
            cursor.move(0, -1, 0);
            BlockState state = level.getBlockState(cursor);
            if (!state.isAir()) {
                return state.is(CLOUD.get());
            }
        }
        // Only void below. Refuse if the clouds are overhead.
        for (int y = pos.getY() + 1; y <= CloudFloorFeature.TOP_Y; y++) {
            if (level.getBlockState(cursor.setY(y)).is(CLOUD.get())) {
                return true;
            }
        }
        return false;
    }
}
