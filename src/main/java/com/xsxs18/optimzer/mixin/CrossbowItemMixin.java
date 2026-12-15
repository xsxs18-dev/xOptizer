package com.xsxs18.optimzer.mixin;

import com.xsxs18.optimzer.feature.Crossbows;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {
    @Inject(method = "onUseTick", at = @At("HEAD"))
    private void xso$loading(Level level, LivingEntity entity, ItemStack stack, int ticksRemaining, CallbackInfo ci) {
        if (level.isClientSide() && entity instanceof LocalPlayer player) {
            Crossbows.useTick(player, stack, ticksRemaining);
        }
    }

    @Inject(method = "use", at = @At("HEAD"))
    private void xso$beforeUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide() && player instanceof LocalPlayer local) {
            Crossbows.beforeUse(local, hand);
        }
    }

    @Inject(method = "use", at = @At("RETURN"))
    private void xso$afterUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide() && player instanceof LocalPlayer local) {
            Crossbows.afterUse(local, hand);
        }
    }
}
