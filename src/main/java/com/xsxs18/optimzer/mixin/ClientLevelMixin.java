package com.xsxs18.optimzer.mixin;

import com.xsxs18.optimzer.feature.Crystals;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    // The server answers block clicks in order, after everything we sent before them.
    @Inject(method = "handleBlockChangedAck", at = @At("HEAD"))
    private void xso$acknowledged(int sequence, CallbackInfo ci) {
        Crystals.acknowledged(sequence);
    }
}
