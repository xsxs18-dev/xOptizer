package com.xsxs18.optimzer.feature;

import com.xsxs18.optimzer.Opt;
import com.xsxs18.optimzer.sync.Echoes;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.MaceItem;

/**
 * Maces. A smash attack's sound and dust come from the server, so on ping they land well after your hit. Here they play
 * the moment you hit, picked the same way the server picks them, and the server's copy is left out. Damage, knockback,
 * the bounce and whether the smash happens at all stay with the server.
 */
public final class Maces {
    private static final int SMASH_PARTICLES = 2013;

    private Maces() {
    }

    /** Just before our attack on this entity goes out. */
    public static void attacking(LocalPlayer player, Entity target) {
        if (!(target instanceof LivingEntity living) || !living.isAlive() || living.isBlocking()) {
            return;
        }
        if (!(player.getMainHandItem().getItem() instanceof MaceItem) || !MaceItem.canSmashAttack(player) || !Opt.on(Opt.MACES)) {
            return;
        }
        SoundEvent sound;
        if (living.onGround()) {
            sound = player.fallDistance > 5.0 ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND;
        } else {
            sound = SoundEvents.MACE_SMASH_AIR;
        }
        if (!player.isSilent()) {
            player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F, false);
            Echoes.expectSound(sound, player.position(), 4.0);
        }
        if (living.onGround()) {
            BlockPos ground = living.getOnPos();
            player.level().levelEvent(null, SMASH_PARTICLES, ground, 750);
            Echoes.expectEvent(SMASH_PARTICLES, ground, 3.0);
        }
    }
}
