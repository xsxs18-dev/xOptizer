package com.xsxs18.xoptizer.mixin;

import com.xsxs18.xoptizer.feature.Projectiles;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
public abstract class ProjectileMixin {
    @Inject(method = "hitTargetOrDeflectSelf", at = @At("RETURN"))
    private void xop$landed(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> cir) {
        if (cir.getReturnValue() == ProjectileDeflection.NONE) {
            Projectiles.oursHit((Projectile) (Object) this, hit);
        }
    }
}
