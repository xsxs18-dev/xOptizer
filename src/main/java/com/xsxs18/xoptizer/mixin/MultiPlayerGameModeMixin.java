package com.xsxs18.xoptizer.mixin;

import com.xsxs18.xoptizer.feature.Anchors;
import com.xsxs18.xoptizer.feature.Crossbows;
import com.xsxs18.xoptizer.feature.Crystals;
import com.xsxs18.xoptizer.feature.Maces;
import com.xsxs18.xoptizer.feature.Spears;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "attack", at = @At("HEAD"))
    private void xop$attacking(Player player, Entity target, CallbackInfo ci) {
        if (player instanceof LocalPlayer local) {
            Maces.attacking(local, target);
        }
    }

    @Inject(method = "attack", at = @At("RETURN"))
    private void xop$attacked(Player player, Entity target, CallbackInfo ci) {
        if (player == this.minecraft.player) {
            Crystals.attacked(this.minecraft, target);
        }
    }

    @Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
    private void xop$release(Player player, CallbackInfo ci) {
        if (player instanceof LocalPlayer local && Crossbows.holdRelease(local)) {
            ci.cancel();
        }
    }

    // A ghost anchor cannot be mined; a left click on it must not hold up the next right click as mining does.
    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void xop$noMiningGhost(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (Anchors.isGhost(pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void xop$noMiningGhostHeld(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (Anchors.isGhost(pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "piercingAttack", at = @At("RETURN"))
    private void xop$jabbed(CallbackInfo ci) {
        if (this.minecraft.player != null) {
            Spears.jabbed(this.minecraft.player);
        }
    }
}
