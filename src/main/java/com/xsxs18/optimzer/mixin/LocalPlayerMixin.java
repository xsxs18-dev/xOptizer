package com.xsxs18.optimzer.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.xsxs18.optimzer.feature.Food;
import com.xsxs18.optimzer.sync.UseSync;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Unique
    private boolean xso$wasUsing;

    @Inject(method = "startUsingItem", at = @At("HEAD"))
    private void xso$beforeStart(InteractionHand hand, CallbackInfo ci) {
        this.xso$wasUsing = ((LocalPlayer) (Object) this).isUsingItem();
    }

    @Inject(method = "startUsingItem", at = @At("RETURN"))
    private void xso$started(InteractionHand hand, CallbackInfo ci) {
        if (!this.xso$wasUsing && ((LocalPlayer) (Object) this).isUsingItem()) {
            UseSync.localChanged(true);
        }
    }

    @Inject(method = "stopUsingItem", at = @At("HEAD"))
    private void xso$stopping(CallbackInfo ci) {
        if (((LocalPlayer) (Object) this).isUsingItem()) {
            UseSync.localChanged(false);
        }
    }

    @Inject(method = "onSyncedDataUpdated", at = @At("HEAD"))
    private void xso$serverDataStart(EntityDataAccessor<?> accessor, CallbackInfo ci) {
        UseSync.applyingServer(true);
    }

    @Inject(method = "onSyncedDataUpdated", at = @At("RETURN"))
    private void xso$serverDataEnd(EntityDataAccessor<?> accessor, CallbackInfo ci) {
        UseSync.applyingServer(false);
    }

    // Until the server confirms a bite we finished early, it still thinks we are eating: keep walking at eating speed.
    @ModifyExpressionValue(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean xso$slowInput(boolean using) {
        return using || Food.keepSlowdown();
    }

    @ModifyExpressionValue(method = "isSlowDueToUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean xso$noSprint(boolean using) {
        return using || Food.keepSlowdown();
    }
}
