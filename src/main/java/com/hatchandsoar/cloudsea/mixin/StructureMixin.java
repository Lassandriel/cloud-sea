package com.hatchandsoar.cloudsea.mixin;

import java.util.function.Predicate;

import com.hatchandsoar.cloudsea.HiddenStructures;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Where there is no island, the game puts surface structures at the very
 * bottom of the world, out of sight below the clouds. Such a start is dropped
 * here, before anything is built, so /locate and maps skip it as well.
 */
@Mixin(Structure.class)
abstract class StructureMixin {
    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void cloudSea$skipBelowClouds(RegistryAccess registries, ChunkGenerator generator,
            BiomeSource biomes, RandomState random, StructureTemplateManager templates, long seed,
            ChunkPos chunk, int references, LevelHeightAccessor height,
            Predicate<Holder<Biome>> validBiome, CallbackInfoReturnable<StructureStart> result) {
        StructureStart start = result.getReturnValue();
        StructureStart kept = HiddenStructures.withoutHidden(start, chunk, generator, biomes, random, height);
        if (kept != start) {
            result.setReturnValue(kept);
        }
    }
}
