package com.xsxs18.xoptizer.mixin;

import com.google.common.collect.Iterables;
import com.xsxs18.xoptizer.feature.Crystals;
import com.xsxs18.xoptizer.feature.Projectiles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    // The server answers block clicks in order, after everything we sent before them.
    @Inject(method = "handleBlockChangedAck", at = @At("HEAD"))
    private void xop$acknowledged(int sequence, CallbackInfo ci) {
        Crystals.acknowledged(sequence);
    }

    // Packets about the server's copy of our pearl find it even though it is not in the world.
    @Inject(method = "getEntity(I)Lnet/minecraft/world/entity/Entity;", at = @At("RETURN"), cancellable = true)
    private void xop$heldCopy(int id, CallbackInfoReturnable<Entity> cir) {
        if (cir.getReturnValue() == null) {
            Entity copy = Projectiles.serverCopy(id);
            if (copy != null) {
                cir.setReturnValue(copy);
            }
        }
    }

    @Inject(method = "removeEntity(ILnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"))
    private void xop$removed(int id, Entity.RemovalReason reason, CallbackInfo ci) {
        Projectiles.serverRemoved(id);
    }

    // The list every renderer draws entities from. Hidden crystals leave it, not only the vanilla draw call.
    @Inject(method = "entitiesForRendering", at = @At("RETURN"), cancellable = true)
    private void xop$hideCrystals(CallbackInfoReturnable<Iterable<Entity>> cir) {
        if (Crystals.anyHidden()) {
            cir.setReturnValue(Iterables.filter(cir.getReturnValue(), e -> !Crystals.isHidden(e)));
        }
    }
}
