package com.xsxs18.optimzer.mixin;

import com.xsxs18.optimzer.feature.Projectiles;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
public abstract class ProjectileMixin {
    @Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"), cancellable = true)
    private void xso$hiddenCopy(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> cir) {
        // Ours already landed there with its particles; the hidden server copy does not need to again.
        if (Projectiles.isHiddenServerCopy((Projectile) (Object) this)) {
            cir.setReturnValue(ProjectileDeflection.NONE);
        }
    }

    @Inject(method = "hitTargetOrDeflectSelf", at = @At("RETURN"))
    private void xso$landed(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> cir) {
        if (cir.getReturnValue() == ProjectileDeflection.NONE) {
            Projectiles.oursHit((Projectile) (Object) this);
        }
    }
}
