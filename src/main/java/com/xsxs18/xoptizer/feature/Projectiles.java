package com.xsxs18.xoptizer.feature;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.XOptizer;
import com.xsxs18.xoptizer.sync.Echoes;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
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
 * way out. Here a pearl of your own flies the moment you throw, with the throw sound. The server's pearl still
 * arrives, but it is not put into your world while yours is in the air: there is only ever one pearl to see, whatever
 * renders the world. Its position keeps coming in from the server, and as long as it follows the path yours took,
 * yours stays. When the server's pearl is gone (it landed), so is yours. If the two part ways (something knocked the
 * real one aside) yours disappears and the real one is put into your world where the server says it is. Where you
 * land, and when, is always the server's pearl.
 */
public final class Projectiles {
    private static final int FIRST_ID = -1_400_000_000;

    private static final class Thrown {
        final Projectile ours;
        final long thrownAt;
        final Vec3 origin;
        final List<Vec3> path = new ArrayList<>();
        Entity server;
        boolean serverGone;
        long landedAt;

        Thrown(Projectile ours) {
            this.ours = ours;
            this.thrownAt = Opt.now();
            this.origin = ours.position();
            this.path.add(this.origin);
        }
    }

    private static final List<Thrown> THROWN = new ArrayList<>();
    private static final IntSet OURS = new IntOpenHashSet();
    private static final Int2ObjectMap<Thrown> BY_SERVER_ID = new Int2ObjectOpenHashMap<>();
    private static int nextId = FIRST_ID;
    /** Read by the in-game test. */
    public static int thrownCount;
    public static int pairedCount;
    public static int handedOver;
    private static int unmatchedLogged;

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

    /**
     * The server sent a new projectile, already built but not yet in our world. True means it is the server's copy of
     * one we threw: it stays out of the world while ours stands in for it.
     */
    public static boolean claim(Entity entity, int ownerId) {
        if (THROWN.isEmpty() || !(entity instanceof Projectile)) {
            return false;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        boolean ownedByUs = ownerId == player.getId();
        // Some servers leave the owner out, and proxies can rewrite entity ids. If the owner is nobody we know, the
        // projectile has to start where ours did. Someone else's projectile is never taken.
        boolean ownerUnknown = !ownedByUs && (ownerId == 0 || player.level().getEntity(ownerId) == null);
        long oldest = Opt.now() - Opt.answerWindowMs();
        for (Thrown thrown : THROWN) {
            if (thrown.server != null || thrown.ours.getType() != entity.getType() || thrown.thrownAt < oldest) {
                continue;
            }
            if (ownedByUs || ownerUnknown && thrown.origin.distanceToSqr(entity.position()) < 9.0) {
                thrown.server = entity;
                BY_SERVER_ID.put(entity.getId(), thrown);
                pairedCount++;
                return true;
            }
        }
        return false;
    }

    /** The server keeps talking about its copy by id: moves, speed, removal. Those go to the copy we hold. */
    public static Entity serverCopy(int id) {
        if (BY_SERVER_ID.isEmpty()) {
            return null;
        }
        Thrown thrown = BY_SERVER_ID.get(id);
        return thrown == null ? null : thrown.server;
    }

    public static void serverRemoved(int id) {
        if (!BY_SERVER_ID.isEmpty()) {
            Thrown thrown = BY_SERVER_ID.get(id);
            if (thrown != null) {
                thrown.serverGone = true;
            }
        }
    }

    /** Server copies held out of the world right now. */
    public static int serverHeld() {
        return BY_SERVER_ID.size();
    }

    public static boolean isOurs(Entity entity) {
        return !OURS.isEmpty() && OURS.contains(entity.getId());
    }

    /** Ours hit something. The server's one will land there too; ours is done. */
    public static void oursHit(Projectile projectile) {
        if (isOurs(projectile)) {
            projectile.discard();
        }
    }

    public static void tick(ClientLevel level) {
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
                // The server never threw it (cooldown, ran out, ...), or we could not tell which one is ours.
                done = now - thrown.thrownAt > window;
                if (done && unmatchedLogged < 3) {
                    unmatchedLogged++;
                    XOptizer.LOG.info("No server {} matched the one thrown {} ms ago (ping {} ms)",
                            thrown.ours.getType().getDescription().getString(), now - thrown.thrownAt, Opt.ping());
                }
            } else if (thrown.serverGone) {
                done = true;
            } else {
                Vec3 serverAt = thrown.server.getPositionCodec().getBase();
                boolean apart = !onPath(thrown, serverAt);
                boolean stillFlying = thrown.landedAt != 0 && now - thrown.landedAt > window;
                if (apart || stillFlying) {
                    handOver(level, thrown, serverAt);
                }
                done = apart || stillFlying;
            }
            if (done) {
                finish(thrown);
                it.remove();
            }
        }
    }

    public static void reset() {
        for (Thrown thrown : THROWN) {
            finish(thrown);
        }
        THROWN.clear();
        OURS.clear();
        BY_SERVER_ID.clear();
    }

    /** The real one goes on without ours: it joins our world where the server last put it. */
    private static void handOver(ClientLevel level, Thrown thrown, Vec3 serverAt) {
        Entity server = thrown.server;
        BY_SERVER_ID.remove(server.getId());
        thrown.server = null;
        server.snapTo(serverAt.x, serverAt.y, serverAt.z);
        level.addEntity(server);
        handedOver++;
    }

    private static void finish(Thrown thrown) {
        if (!thrown.ours.isRemoved()) {
            thrown.ours.discard();
        }
        OURS.remove(thrown.ours.getId());
        if (thrown.server != null) {
            BY_SERVER_ID.remove(thrown.server.getId());
        }
    }

    private static SoundEvent windChargeThrow() {
        //? if >=26.4 {
        return SoundEvents.WIND_CHARGE_THROW.value();
        //?} else {
        /*return SoundEvents.WIND_CHARGE_THROW;*/
        //?}
    }

    /** Close enough to the path ours flew, allowing for the server's small random spread over distance. */
    private static boolean onPath(Thrown thrown, Vec3 at) {
        List<Vec3> path = thrown.path;
        Vec3 start = path.getFirst();
        double allowed = 1.5 + 0.05 * start.distanceTo(at);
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
