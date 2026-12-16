package com.xsxs18.xoptizer.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.xsxs18.xoptizer.feature.Food;
import com.xsxs18.xoptizer.sync.UseSync;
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
    private boolean xop$wasUsing;

    @Inject(method = "startUsingItem", at = @At("HEAD"))
    private void xop$beforeStart(InteractionHand hand, CallbackInfo ci) {
        this.xop$wasUsing = ((LocalPlayer) (Object) this).isUsingItem();
    }

    @Inject(method = "startUsingItem", at = @At("RETURN"))
    private void xop$started(InteractionHand hand, CallbackInfo ci) {
        if (!this.xop$wasUsing && ((LocalPlayer) (Object) this).isUsingItem()) {
            UseSync.localChanged(true);
        }
    }

    @Inject(method = "stopUsingItem", at = @At("HEAD"))
    private void xop$stopping(CallbackInfo ci) {
        if (((LocalPlayer) (Object) this).isUsingItem()) {
            UseSync.localChanged(false);
        }
    }

    @Inject(method = "onSyncedDataUpdated", at = @At("HEAD"))
    private void xop$serverDataStart(EntityDataAccessor<?> accessor, CallbackInfo ci) {
        UseSync.applyingServer(true);
    }

    @Inject(method = "onSyncedDataUpdated", at = @At("RETURN"))
    private void xop$serverDataEnd(EntityDataAccessor<?> accessor, CallbackInfo ci) {
        UseSync.applyingServer(false);
    }

    // Until the server confirms a bite we finished early, it still thinks we are eating: keep walking at eating speed.
    @ModifyExpressionValue(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean xop$slowInput(boolean using) {
        return using || Food.keepSlowdown();
    }

    @ModifyExpressionValue(method = "isSlowDueToUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean xop$noSprint(boolean using) {
        return using || Food.keepSlowdown();
    }
}
