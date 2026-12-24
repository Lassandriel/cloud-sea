package com.hatchandsoar.cloudsea.mixin;

import com.hatchandsoar.cloudsea.DistantClouds;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Far clouds always get full sky light, like the block model does for near
 * clouds. See {@link DistantClouds}.
 *
 * Only applied when Distant Horizons is installed, see the requiredMods entry
 * in neoforge.mods.toml.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.generation.DhLightingEngine", remap = false)
abstract class DistantCloudLightMixin {
    @Inject(method = "bakeDataSourceSkyLight", at = @At("RETURN"))
    private void cloudSea$lightClouds(@Coerce Object section, int maxSkyLight, CallbackInfo callback) {
        if (maxSkyLight > 0) {
            DistantClouds.light(section);
        }
    }
}
