package com.xsxs18.optimzer.feature;

import com.xsxs18.optimzer.Opt;
import com.xsxs18.optimzer.sync.Echoes;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Ender pearls and wind charges.
 * <p>
 * A thrown pearl only shows up once the server has made it and told you, so on ping it appears late and already some
 * way out. Here a pearl of your own flies the moment you throw, with the throw sound. When the server's pearl arrives
 * it takes over quietly: the server's one is not drawn as long as it follows the path ours took, and ours is gone once
 * the server's one is. If the two part ways (something knocked the real one aside) ours disappears and you see the
 * real one. Where you land, and when, is always the server's pearl.
 */
public final class Projectiles {
    private static final int FIRST_ID = -1_400_000_000;

    private static final class Thrown {
        final Projectile ours;
        final long thrownAt;
        final List<Vec3> path = new ArrayList<>();
        Entity server;
        long landedAt;

        Thrown(Projectile ours) {
            this.ours = ours;
            this.thrownAt = Opt.now();
            this.path.add(ours.position());
        }
    }

    private static final List<Thrown> THROWN = new ArrayList<>();
    private static final IntSet OURS = new IntOpenHashSet();
    private static final IntSet HIDDEN = new IntOpenHashSet();
    private static int nextId = FIRST_ID;
    /** Read by the in-game test. */
    public static int thrownCount;
    public static int pairedCount;

    private Projectiles() {
    }

    /** Start of EnderpearlItem.use / WindChargeItem.use on our side. The cooldown check already passed. */
    public static void throwing(Level level, LocalPlayer player, InteractionHand hand, boolean pearl) {
        if (!(level instanceof ClientLevel client) || !Opt.on(pearl ? Opt.PEARLS : Opt.WIND_CHARGES)) {
            return;
        }
        Projectile ours = pearl
                ? new ThrownEnderpearl(client, player, player.getItemInHand(hand).copyWithCount(1))
                : new WindCharge(player, client, player.position().x(), player.getEyePosition().y(), player.position().z());
        ours.setId(nextId);
        nextId = nextId <= FIRST_ID - 1_000_000 ? FIRST_ID : nextId - 1;
        // Same direction and speed as the server's, without its small random spread.
        ours.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 0.0F);
        client.addEntity(ours);
        OURS.add(ours.getId());
        THROWN.add(new Thrown(ours));
        thrownCount++;

        SoundEvent sound = pearl ? SoundEvents.ENDER_PEARL_THROW : windChargeThrow();
        float pitch = 0.4F / (client.getRandom().nextFloat() * 0.4F + 0.8F);
        client.playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.NEUTRAL, 0.5F, pitch, false);
        Echoes.expectSound(sound, player.position(), 4.0);
    }

    /** A projectile the server added. If it is one we threw, it is paired with ours. */
    public static void serverAdded(Entity entity, int ownerId) {
        if (THROWN.isEmpty() || !(entity instanceof Projectile)) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || ownerId != player.getId()) {
            return;
        }
        for (Thrown thrown : THROWN) {
            if (thrown.server == null && thrown.ours.getType() == entity.getType()) {
                thrown.server = entity;
                HIDDEN.add(entity.getId());
                pairedCount++;
                return;
            }
        }
    }

    public static boolean isOurs(Entity entity) {
        return !OURS.isEmpty() && OURS.contains(entity.getId());
    }

    /** The server's copy of a projectile we are already showing. */
    public static boolean isHiddenServerCopy(Entity entity) {
        return !HIDDEN.isEmpty() && HIDDEN.contains(entity.getId());
    }

    /** Ours hit something. The server's one will land there too; ours is done. */
    public static void oursHit(Projectile projectile) {
        if (isOurs(projectile)) {
            projectile.discard();
        }
    }

    public static void tick() {
        if (THROWN.isEmpty()) {
            return;
        }
        long now = Opt.now();
        long window = Opt.answerWindowMs();
        for (Iterator<Thrown> it = THROWN.iterator(); it.hasNext(); ) {
            Thrown thrown = it.next();
            if (!thrown.ours.isRemoved()) {
                thrown.path.add(thrown.ours.position());
            } else if (thrown.landedAt == 0) {
                thrown.landedAt = now;
            }
            boolean done;
            if (thrown.server == null) {
                // The server never threw it (cooldown, ran out, ...): ours goes away.
                done = now - thrown.thrownAt > window;
            } else if (thrown.server.isRemoved()) {
                done = true;
            } else {
                done = !onPath(thrown, thrown.server.position()) || thrown.landedAt != 0 && now - thrown.landedAt > window;
            }
            if (done) {
                finish(thrown);
                it.remove();
            }
        }
    }

    private static SoundEvent windChargeThrow() {
        //? if >=26.4 {
        return SoundEvents.WIND_CHARGE_THROW.value();
        //?} else {
        /*return SoundEvents.WIND_CHARGE_THROW;*/
        //?}
    }

    public static void reset() {
        for (Thrown thrown : THROWN) {
            finish(thrown);
        }
        THROWN.clear();
        OURS.clear();
        HIDDEN.clear();
    }

    private static void finish(Thrown thrown) {
        if (!thrown.ours.isRemoved()) {
            thrown.ours.discard();
        }
        OURS.remove(thrown.ours.getId());
        if (thrown.server != null) {
            HIDDEN.remove(thrown.server.getId());
        }
    }

    /** Close enough to the path ours flew, allowing for the server's small random spread over distance. */
    private static boolean onPath(Thrown thrown, Vec3 at) {
        List<Vec3> path = thrown.path;
        Vec3 start = path.getFirst();
        double allowed = 1.25 + 0.04 * start.distanceTo(at);
        double allowedSq = allowed * allowed;
        if (path.size() == 1) {
            return start.distanceToSqr(at) <= allowedSq;
        }
        for (int i = 1; i < path.size(); i++) {
            if (segmentDistSq(path.get(i - 1), path.get(i), at) <= allowedSq) {
                return true;
            }
        }
        return false;
    }

    private static double segmentDistSq(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        double t = lenSq < 1.0E-9 ? 0.0 : Math.clamp(p.subtract(a).dot(ab) / lenSq, 0.0, 1.0);
        return a.add(ab.scale(t)).distanceToSqr(p);
    }
}
