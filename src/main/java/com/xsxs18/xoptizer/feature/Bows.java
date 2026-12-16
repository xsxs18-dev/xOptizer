package com.xsxs18.xoptizer.feature;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.sync.Echoes;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Bows. The draw is already yours in vanilla; what lags is everything around it. The shot sound comes back from the
 * server, and the server's late "started using" and "stopped using" messages restart or cut your next draw when you
 * shoot fast (that part is handled in {@link com.xsxs18.xoptizer.sync.UseSync}). Here the shot sounds the moment you
 * let go.
 */
public final class Bows {
    private Bows() {
    }

    /** Start of BowItem.releaseUsing on our side. */
    public static void released(LocalPlayer player, ItemStack bow, int remainingTicks) {
        if (player.getProjectile(bow).isEmpty()) {
            return;
        }
        float power = BowItem.getPowerForTime(bow.getUseDuration(player) - remainingTicks);
        if (power < 0.1F) {
            return;
        }
        if (!Opt.on(Opt.BOWS)) {
            Projectiles.arrowsShot(player, bow, List.of(player.getProjectile(bow)), power * 3.0F, false, power == 1.0F);
            return;
        }
        float pitch = 1.0F / (player.getRandom().nextFloat() * 0.4F + 1.2F) + power * 0.5F;
        player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F, pitch, false);
        Echoes.expectSound(SoundEvents.ARROW_SHOOT, player.position(), 4.0);
        Projectiles.arrowsShot(player, bow, List.of(player.getProjectile(bow)), power * 3.0F, false, power == 1.0F);
    }
}
