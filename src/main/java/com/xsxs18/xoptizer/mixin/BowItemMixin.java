package com.xsxs18.xoptizer.mixin;

import com.xsxs18.xoptizer.feature.Bows;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BowItem.class)
public abstract class BowItemMixin {
    @Inject(method = "releaseUsing", at = @At("HEAD"))
    private void xop$released(ItemStack stack, Level level, LivingEntity entity, int remainingTicks, CallbackInfoReturnable<Boolean> cir) {
        if (level.isClientSide() && entity instanceof LocalPlayer player) {
            Bows.released(player, stack, remainingTicks);
        }
    }
}
