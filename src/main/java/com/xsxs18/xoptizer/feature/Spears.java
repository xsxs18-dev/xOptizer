package com.xsxs18.xoptizer.feature;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.sync.Echoes;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.level.ClipContext;

/**
 * Spears. Holding a charge goes through {@link com.xsxs18.xoptizer.sync.UseSync}, so the server's late messages no
 * longer cut a fresh charge short. A jab already sounds on your side in vanilla, but its hit sound comes from the
 * server; here it plays right away when the jab lands on something on your screen.
 */
public final class Spears {
    private Spears() {
    }

    /** Right after our jab went out. */
    public static void jabbed(LocalPlayer player) {
        if (!Opt.on(Opt.SPEARS)) {
            return;
        }
        ItemStack spear = player.getMainHandItem();
        PiercingWeapon piercing = spear.get(DataComponents.PIERCING_WEAPON);
        if (piercing == null || piercing.hitSound().isEmpty()) {
            return;
        }
        //? if >=26.1 {
        AttackRange range = player.getAttackRangeWith(spear);
        //?} else {
        /*AttackRange range = player.entityAttackRange();
        *///?}
        boolean hits = ProjectileUtil.getHitEntitiesAlong(player, range, e -> PiercingWeapon.canHitEntity(player, e), ClipContext.Block.COLLIDER)
                .map(block -> false, entities -> !entities.isEmpty());
        if (hits) {
            var sound = piercing.hitSound().get().value();
            player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, player.getSoundSource(), 1.0F, 1.0F, false);
            Echoes.expectSound(sound, player.position(), 4.0);
        }
    }
}
