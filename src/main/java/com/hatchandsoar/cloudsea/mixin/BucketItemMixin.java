package com.hatchandsoar.cloudsea.mixin;

import com.hatchandsoar.cloudsea.CloudZone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No water or lava right above the clouds. Pouring a bucket has no event of its own. */
@Mixin(BucketItem.class)
abstract class BucketItemMixin {
    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;"
            + "Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void cloudSea$keepCloudsDry(Player player, Level level, BlockPos pos, BlockHitResult hit,
            ItemStack container, CallbackInfoReturnable<Boolean> result) {
        if (!CloudZone.mayPlace(level, pos, player)) {
            CloudZone.refuse(player);
            result.setReturnValue(false);
        }
    }
}
