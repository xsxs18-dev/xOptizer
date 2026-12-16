package com.xsxs18.xoptizer.mixin;

import com.xsxs18.xoptizer.feature.Anchors;
import com.xsxs18.xoptizer.feature.Crystals;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startAttack", at = @At("HEAD"))
    private void xop$beforeAttack(CallbackInfoReturnable<Boolean> cir) {
        Crystals.beforeAttack((Minecraft) (Object) this);
        Anchors.beforeAttack((Minecraft) (Object) this);
    }

    @Inject(method = "startAttack", at = @At("RETURN"))
    private void xop$afterAttack(CallbackInfoReturnable<Boolean> cir) {
        Anchors.afterAttack((Minecraft) (Object) this);
        Crystals.afterAttack((Minecraft) (Object) this);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void xop$beforeUse(CallbackInfo ci) {
        Crystals.beforeUse((Minecraft) (Object) this);
    }

    // The item of the hand being tried: the only ItemStack local of startUseItem, stored before the crosshair is read.
    @ModifyVariable(method = "startUseItem", at = @At("STORE"), ordinal = 0)
    private ItemStack xop$handTried(ItemStack held) {
        Crystals.handTried((Minecraft) (Object) this, held);
        return held;
    }

    @Inject(method = "startUseItem", at = @At("RETURN"))
    private void xop$afterUse(CallbackInfo ci) {
        Crystals.afterUse((Minecraft) (Object) this);
    }
}
