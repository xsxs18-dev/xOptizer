package com.xsxs18.optimzer.mixin;

import com.xsxs18.optimzer.feature.Projectiles;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.WindChargeItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WindChargeItem.class)
public abstract class WindChargeItemMixin {
    @Inject(method = "use", at = @At("HEAD"))
    private void xso$throwing(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide() && player instanceof LocalPlayer local) {
            Projectiles.throwing(level, local, hand, false);
        }
    }
}
