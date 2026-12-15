package com.xsxs18.optimzer.mixin;

import com.xsxs18.optimzer.feature.Crossbows;
import com.xsxs18.optimzer.feature.Crystals;
import com.xsxs18.optimzer.feature.Maces;
import com.xsxs18.optimzer.feature.Spears;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "attack", at = @At("HEAD"))
    private void xso$attacking(Player player, Entity target, CallbackInfo ci) {
        if (player instanceof LocalPlayer local) {
            Maces.attacking(local, target);
        }
    }

    @Inject(method = "attack", at = @At("RETURN"))
    private void xso$attacked(Player player, Entity target, CallbackInfo ci) {
        if (player == this.minecraft.player) {
            Crystals.attacked(this.minecraft, target);
        }
    }

    @Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
    private void xso$release(Player player, CallbackInfo ci) {
        if (player instanceof LocalPlayer local && Crossbows.holdRelease(local)) {
            ci.cancel();
        }
    }

    @Inject(method = "piercingAttack", at = @At("RETURN"))
    private void xso$jabbed(CallbackInfo ci) {
        if (this.minecraft.player != null) {
            Spears.jabbed(this.minecraft.player);
        }
    }
}
