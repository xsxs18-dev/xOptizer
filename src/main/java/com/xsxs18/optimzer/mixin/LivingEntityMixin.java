package com.xsxs18.optimzer.mixin;

import com.xsxs18.optimzer.feature.Food;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "updateUsingItem", at = @At("RETURN"))
    private void xso$usedOneTick(ItemStack useItem, CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player) {
            Food.afterUseTick(player, useItem);
        }
    }
}
