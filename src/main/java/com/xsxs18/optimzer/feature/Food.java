package com.xsxs18.optimzer.feature;

import com.xsxs18.optimzer.Opt;
import com.xsxs18.optimzer.config.Config;
import com.xsxs18.optimzer.mixin.LivingEntityAccessor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

/**
 * Food, potions and everything else you hold right click to consume.
 * <p>
 * Vanilla keeps you in the eating animation until the server says the bite is done, so every item costs you your ping
 * on top of its eat time. The server counts the same ticks we do, so we finish on our side on exactly the tick it
 * finishes, the same way vanilla does when the server's message arrives. The server still decides what the food
 * actually does (hunger, absorption, effects); its late "done" message is then left out.
 */
public final class Food {
    private static int unconfirmed;
    /** Read by the in-game test. */
    public static int finishedEarly;
    public static int confirmed;
    private static long lastFinish;

    private Food() {
    }

    /** End of LivingEntity.updateUsingItem for the local player: the use counter just went down by one. */
    public static void afterUseTick(LocalPlayer player, ItemStack useItem) {
        if (player.getUseItemRemainingTicks() != 0 || !player.isUsingItem() || !useItem.has(DataComponents.CONSUMABLE)) {
            return;
        }
        if (!Opt.on(Opt.FOOD)) {
            return;
        }
        expire();
        unconfirmed++;
        finishedEarly++;
        lastFinish = Opt.now();
        ((LivingEntityAccessor) player).xso$completeUsingItem();
    }

    /** The server's "you finished using your item". False when it only confirms a finish we already did. */
    public static boolean serverFinished() {
        expire();
        if (unconfirmed > 0) {
            unconfirmed--;
            confirmed++;
            return false;
        }
        return true;
    }

    /**
     * Until the server confirms, it still thinks you are eating. Some anticheats check that you walked slowly for that
     * long, so by default we keep the eating slowdown until then.
     */
    public static boolean keepSlowdown() {
        expire();
        return unconfirmed > 0 && Config.get().foodKeepSlowdown && Opt.on(Opt.FOOD);
    }

    public static void reset() {
        unconfirmed = 0;
    }

    private static void expire() {
        if (unconfirmed > 0 && Opt.now() - lastFinish > Opt.answerWindowMs()) {
            unconfirmed = 0;
        }
    }
}
