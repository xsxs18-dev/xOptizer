package com.xsxs18.xoptizer.mixin;

import com.xsxs18.xoptizer.feature.Projectiles;
import com.xsxs18.xoptizer.feature.Projectiles.Kind;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.WindChargeItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Everything thrown by hand. Each of these items declares its own use, which only spawns on the server. */
@Mixin({EnderpearlItem.class, WindChargeItem.class, ExperienceBottleItem.class, ThrowablePotionItem.class, SnowballItem.class, EggItem.class})
public abstract class ThrowItemMixin {
    @Inject(method = "use", at = @At("HEAD"))
    private void xop$throwing(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!level.isClientSide() || !(player instanceof LocalPlayer local)) {
            return;
        }
        Object item = this;
        Kind kind = item instanceof EnderpearlItem ? Kind.PEARL
                : item instanceof WindChargeItem ? Kind.WIND_CHARGE
                : item instanceof ExperienceBottleItem ? Kind.XP_BOTTLE
                : item instanceof ThrowablePotionItem ? Kind.POTION
                : Kind.THROWABLE;
        Projectiles.throwing(level, local, hand, kind);
    }
}
