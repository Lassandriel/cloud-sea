package com.hatchandsoar.cloudsea;

import java.util.List;
import java.util.Set;

import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/** Finds structures that would end up below the clouds because there is no island at that place. */
public final class HiddenStructures {
    /** Biomes that get the cloud floor. The biome modifier uses the same tag. */
    private static final TagKey<Biome> HAS_CLOUD_FLOOR = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(CloudSea.MOD_ID, "has_cloud_floor"));

    /**
     * These carry a placeholder height until their blocks are placed (ocean
     * ruins Y 90, for example), so their box says nothing about where they end
     * up. The ground below them is checked instead.
     */
    private static final Set<StructureType<?>> PLACED_ON_GROUND_LATER = Set.of(StructureType.OCEAN_RUIN,
            StructureType.SHIPWRECK, StructureType.IGLOO, StructureType.SWAMP_HUT, StructureType.BURIED_TREASURE);

    private HiddenStructures() {
    }

    /** Returns the start unchanged, without its hidden pieces, or INVALID_START when nothing is left. */
    public static StructureStart withoutHidden(StructureStart start, ChunkPos chunk, ChunkGenerator generator,
            BiomeSource biomes, RandomState random, LevelHeightAccessor height) {
        // Strongholds are left alone: they lead to the End.
        if (!start.isValid() || start.getStructure().type() == StructureType.STRONGHOLD) {
            return start;
        }
        if (!PLACED_ON_GROUND_LATER.contains(start.getStructure().type())) {
            BoundingBox box = start.getBoundingBox();
            boolean hidden = box.minY() < CloudFloorFeature.BOTTOM_Y && box.maxY() < CloudFloorFeature.TOP_Y;
            return hidden && hasCloudFloor(chunk, biomes, random) ? StructureStart.INVALID_START : start;
        }
        if (!hasCloudFloor(chunk, biomes, random)) {
            return start;
        }
        List<StructurePiece> pieces = start.getPieces();
        List<StructurePiece> kept = pieces.stream()
                .filter(piece -> hasGround(piece.getBoundingBox(), generator, random, height)).toList();
        if (kept.size() == pieces.size()) {
            return start;
        }
        // An ocean ruin is a loose group, so each piece stands on its own. The others belong together.
        if (kept.isEmpty() || start.getStructure().type() != StructureType.OCEAN_RUIN) {
            return StructureStart.INVALID_START;
        }
        return new StructureStart(start.getStructure(), start.getChunkPos(), start.getReferences(),
                new PiecesContainer(kept));
    }

    /** True when there is an island below all four corners and the middle. */
    private static boolean hasGround(BoundingBox box, ChunkGenerator generator, RandomState random,
            LevelHeightAccessor height) {
        int middleX = (box.minX() + box.maxX()) / 2;
        int middleZ = (box.minZ() + box.maxZ()) / 2;
        int[][] columns = {{middleX, middleZ}, {box.minX(), box.minZ()}, {box.minX(), box.maxZ()},
                {box.maxX(), box.minZ()}, {box.maxX(), box.maxZ()}};
        for (int[] column : columns) {
            if (generator.getBaseHeight(column[0], column[1], Heightmap.Types.OCEAN_FLOOR_WG, height, random)
                    < CloudFloorFeature.BOTTOM_Y) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasCloudFloor(ChunkPos chunk, BiomeSource biomes, RandomState random) {
        return biomes.getNoiseBiome(QuartPos.fromBlock(chunk.getMiddleBlockX()),
                QuartPos.fromBlock(CloudFloorFeature.BOTTOM_Y), QuartPos.fromBlock(chunk.getMiddleBlockZ()),
                random.sampler()).is(HAS_CLOUD_FLOOR);
    }
}
