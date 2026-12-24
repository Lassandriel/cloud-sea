package com.hatchandsoar.cloudsea;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * Fills the bottom of each chunk with cloud blocks. It runs as the very last
 * decoration step, so every other feature and structure has already been
 * placed and saw only the void: nothing ends up standing on the clouds.
 * Only air is replaced, so low islands keep their own blocks.
 */
public class CloudFloorFeature extends Feature<NoneFeatureConfiguration> {
    /** Solid from here up to the noisy top; matches the world's min_y. */
    private static final int BOTTOM_Y = -48;
    /** Above this height there is never cloud. */
    static final int TOP_Y = -8;
    private static final double PUFF_STRENGTH = 0.7;
    private static final double PUFF_Y_SCALE = 1.5;

    private static final Map<Long, NormalNoise> NOISE_BY_SEED = new ConcurrentHashMap<>();

    public CloudFloorFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        NormalNoise puffs = NOISE_BY_SEED.computeIfAbsent(level.getSeed(), seed ->
                NormalNoise.create(new XoroshiroRandomSource(seed ^ 0x636C6F7564L),
                        new NormalNoise.NoiseParameters(-5, 1.0, 1.0, 0.5)));
        BlockState cloud = CloudSea.CLOUD.get().defaultBlockState();
        ChunkPos chunk = new ChunkPos(context.origin());
        int bottom = Math.max(BOTTOM_Y, level.getMinBuildHeight());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;

        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                for (int y = bottom; y <= TOP_Y; y++) {
                    // Same shape as a density function: a falling gradient plus 3D noise.
                    double gradient = 1.0 - 2.0 * (y - BOTTOM_Y) / (double) (TOP_Y - BOTTOM_Y);
                    double density = gradient + PUFF_STRENGTH * puffs.getValue(x, y * PUFF_Y_SCALE, z);
                    if (density <= 0) {
                        continue;
                    }
                    pos.set(x, y, z);
                    if (level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, cloud, 2);
                        placed = true;
                    }
                }
            }
        }
        return placed;
    }
}
