package com.xsxs18.xoptizer.feature;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.XOptizer;
import com.xsxs18.xoptizer.config.Config;
import com.xsxs18.xoptizer.mixin.AbstractArrowAccessor;
import com.xsxs18.xoptizer.sync.Echoes;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Everything you throw or shoot: ender pearls, wind charges, experience bottles, splash and lingering potions,
 * snowballs, eggs and arrows from bows and crossbows.
 * <p>
 * A projectile only shows up once the server has made it and told you, so on ping it appears late and already some
 * way out. Here one of your own flies the moment you throw or shoot, with its sound. The server's projectile still
 * arrives, but it is not put into your world while yours is in the air: there is only ever one to see, whatever
 * renders the world. Its position keeps coming in from the server, and as long as it follows the path yours took,
 * yours stays. When yours lands, the landing shows right away too (the splash of a potion or bottle, the puff of a
 * snowball, an arrow sticking in the block). If the two part ways (something knocked the real one aside) yours
 * disappears and the real one is put into your world where the server says it is. What actually happens where it
 * lands is always up to the server's projectile.
 */
public final class Projectiles {
    public enum Kind {
        PEARL(c -> c.pearls),
        WIND_CHARGE(c -> c.windCharges),
        XP_BOTTLE(c -> c.xpBottles),
        POTION(c -> c.potions),
        THROWABLE(c -> c.throwables),
        ARROW(c -> c.arrows);

        final Predicate<Config> setting;

        Kind(Predicate<Config> setting) {
            this.setting = setting;
        }

        public boolean on() {
            return Opt.on(setting);
        }
    }

    private static final int FIRST_ID = -1_400_000_000;
    private static final int XP_BOTTLE_COLOR = -13083194;
    private static final int SPLASH = 2002;
    private static final int SPLASH_INSTANT = 2007;
    private static final int SPLASH_SOUND = 1053;
    private static final int SPLASH_INSTANT_SOUND = 1054;
    private static final byte THROWABLE_POOF = 3;

    private static final class Thrown {
        final Projectile ours;
        final Kind kind;
        final long thrownAt;
        final Vec3 origin;
        final Vec3 velocity;
        final List<Vec3> path = new ArrayList<>();
        Entity server;
        boolean serverGone;
        long landedAt;

        Thrown(Projectile ours, Kind kind) {
            this.ours = ours;
            this.kind = kind;
            this.thrownAt = Opt.now();
            this.origin = ours.position();
            this.velocity = ours.getDeltaMovement();
            this.path.add(this.origin);
        }
    }

    private static final List<Thrown> THROWN = new ArrayList<>();
    private static final Int2ObjectMap<Thrown> BY_OUR_ID = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectMap<Thrown> BY_SERVER_ID = new Int2ObjectOpenHashMap<>();
    private static int nextId = FIRST_ID;
    private static int unmatchedLogged;
    /** Read by the in-game test. */
    public static int thrownCount;
    public static int pairedCount;
    public static int handedOver;
    public static int landingsShown;

    private Projectiles() {
    }

    // ---------------------------------------------------------------- throwing

    /** Start of the item's use on our side, for everything thrown by hand. The cooldown check already passed. */
    public static void throwing(Level level, LocalPlayer player, InteractionHand hand, Kind kind) {
        if (!(level instanceof ClientLevel client) || !kind.on()) {
            return;
        }
        ItemStack stack = player.getItemInHand(hand).copyWithCount(1);
        Projectile ours;
        SoundEvent sound;
        float pitchOffset = 0.0F;
        float power = 1.5F;
        switch (kind) {
            case PEARL -> {
                ours = new ThrownEnderpearl(client, player, stack);
                sound = SoundEvents.ENDER_PEARL_THROW;
            }
            case WIND_CHARGE -> {
                ours = new WindCharge(player, client, player.position().x(), player.getEyePosition().y(), player.position().z());
                sound = windChargeThrow();
            }
            case XP_BOTTLE -> {
                ours = new ThrownExperienceBottle(client, player, stack);
                sound = SoundEvents.EXPERIENCE_BOTTLE_THROW;
                pitchOffset = -20.0F;
                power = 0.7F;
            }
            case POTION -> {
                boolean lingering = stack.is(Items.LINGERING_POTION);
                ours = lingering ? new ThrownLingeringPotion(client, player, stack) : new ThrownSplashPotion(client, player, stack);
                sound = lingering ? SoundEvents.LINGERING_POTION_THROW : SoundEvents.SPLASH_POTION_THROW;
                pitchOffset = -20.0F;
                power = 0.5F;
            }
            case THROWABLE -> {
                boolean egg = !stack.is(Items.SNOWBALL);
                ours = egg ? new ThrownEgg(client, player, stack) : new Snowball(client, player, stack);
                sound = egg ? SoundEvents.EGG_THROW : SoundEvents.SNOWBALL_THROW;
            }
            default -> {
                return;
            }
        }
        // Same direction and speed as the server's, without its small random spread.
        ours.shootFromRotation(player, player.getXRot(), player.getYRot(), pitchOffset, power, 0.0F);
        launch(client, ours, kind);

        float pitch = 0.4F / (client.getRandom().nextFloat() * 0.4F + 0.8F);
        client.playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.NEUTRAL, 0.5F, pitch, false);
        Echoes.expectSound(sound, player.position(), 4.0);
    }

    /**
     * Arrows leaving a bow or crossbow on our side, one per loaded projectile. The weapon's own code already played
     * the shot sound.
     */
    public static void arrowsShot(LocalPlayer player, ItemStack weapon, List<ItemStack> ammo, float power, boolean crossbow, boolean crit) {
        if (!(player.level() instanceof ClientLevel client) || !Kind.ARROW.on()) {
            return;
        }
        int count = ammo.size();
        // Multishot spreads its arrows 10 degrees apart, alternating sides, the way the weapon does.
        float step = count == 1 ? 0.0F : 20.0F / (count - 1);
        float offset = (count - 1) % 2 * step / 2.0F;
        float side = 1.0F;
        for (int i = 0; i < count; i++) {
            ItemStack shot = ammo.get(i);
            float angle = offset + side * ((i + 1) / 2) * step;
            side = -side;
            if (!(shot.getItem() instanceof ArrowItem arrowItem)) {
                continue; // firework rockets are left to the server
            }
            AbstractArrow arrow = arrowItem.createArrow(client, shot.copyWithCount(1), player, weapon);
            if (crit) {
                arrow.setCritArrow(true);
            }
            if (crossbow) {
                arrow.setSoundEvent(SoundEvents.CROSSBOW_HIT);
                Vec3 up = player.getUpVector(1.0F);
                Quaternionf turn = new Quaternionf().setAngleAxis(angle * (float) (Math.PI / 180.0), up.x, up.y, up.z);
                Vector3f direction = player.getViewVector(1.0F).toVector3f().rotate(turn);
                arrow.shoot(direction.x(), direction.y(), direction.z(), power, 0.0F);
            } else {
                arrow.shootFromRotation(player, player.getXRot(), player.getYRot() + angle, 0.0F, power, 0.0F);
            }
            launch(client, arrow, Kind.ARROW);
        }
    }

    private static void launch(ClientLevel level, Projectile ours, Kind kind) {
        ours.setId(nextId);
        nextId = nextId <= FIRST_ID - 1_000_000 ? FIRST_ID : nextId - 1;
        level.addEntity(ours);
        Thrown thrown = new Thrown(ours, kind);
        THROWN.add(thrown);
        BY_OUR_ID.put(ours.getId(), thrown);
        thrownCount++;
    }

    // ---------------------------------------------------------------- the server's projectile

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
        if (!ownedByUs && !ownerUnknown) {
            return false;
        }
        long oldest = Opt.now() - Opt.answerWindowMs();
        Vec3 heading = entity.getDeltaMovement();
        Thrown best = null;
        double bestScore = Double.MAX_VALUE;
        for (Thrown thrown : THROWN) {
            if (thrown.server != null || thrown.ours.getType() != entity.getType() || thrown.thrownAt < oldest) {
                continue;
            }
            if (!ownedByUs && thrown.origin.distanceToSqr(entity.position()) > 9.0) {
                continue;
            }
            // Several arrows from one multishot: the one flying the same way is ours.
            double score = heading.lengthSqr() < 1.0E-6 || thrown.velocity.lengthSqr() < 1.0E-6
                    ? 0.0 : 1.0 - heading.normalize().dot(thrown.velocity.normalize());
            if (score < bestScore) {
                best = thrown;
                bestScore = score;
            }
        }
        if (best == null) {
            return false;
        }
        best.server = entity;
        BY_SERVER_ID.put(entity.getId(), best);
        pairedCount++;
        return true;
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

    /** The server's "snowball burst" for a copy of ours that already burst on our side. */
    public static boolean alreadyShown(Entity entity, byte event) {
        if (event != THROWABLE_POOF || BY_SERVER_ID.isEmpty()) {
            return false;
        }
        Thrown thrown = BY_SERVER_ID.get(entity.getId());
        return thrown != null && thrown.server == entity && thrown.landedAt != 0;
    }

    /** Server copies held out of the world right now. */
    public static int serverHeld() {
        return BY_SERVER_ID.size();
    }

    public static boolean isOurs(Entity entity) {
        return !BY_OUR_ID.isEmpty() && BY_OUR_ID.containsKey(entity.getId());
    }

    // ---------------------------------------------------------------- landing

    /** Ours hit something. What the landing looks like plays now; the server's one lands there a moment later. */
    public static void oursHit(Projectile projectile, HitResult hit) {
        Thrown thrown = BY_OUR_ID.isEmpty() ? null : BY_OUR_ID.get(projectile.getId());
        if (thrown == null || thrown.ours != projectile) {
            return;
        }
        if (projectile instanceof AbstractArrow) {
            // In a block it sticks, like the real one will. Hitting someone is the server's business; ours goes.
            if (hit instanceof EntityHitResult) {
                projectile.discard();
            }
            return;
        }
        ClientLevel level = (ClientLevel) projectile.level();
        BlockPos at = projectile.blockPosition();
        switch (thrown.kind) {
            case XP_BOTTLE -> splash(level, at, XP_BOTTLE_COLOR, false);
            case POTION -> {
                PotionContents contents = projectile instanceof net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion potion
                        ? potion.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
                        : PotionContents.EMPTY;
                boolean instant = contents.potion().map(Holder::value).map(Potion::hasInstantEffects).orElse(false);
                splash(level, at, contents.getColor(), instant);
            }
            case THROWABLE -> {
                projectile.handleEntityEvent(THROWABLE_POOF);
                landingsShown++;
            }
            default -> {
            }
        }
        thrown.landedAt = Opt.now();
        projectile.discard();
    }

    private static void splash(ClientLevel level, BlockPos at, int color, boolean instant) {
        level.levelEvent(null, instant ? SPLASH_INSTANT : SPLASH, at, color);
        Echoes.expectEvent(SPLASH, at, 2.5);
        Echoes.expectEvent(SPLASH_INSTANT, at, 2.5);
        //? if >=26.3 {
        level.levelEvent(null, instant ? SPLASH_INSTANT_SOUND : SPLASH_SOUND, at, 0);
        Echoes.expectEvent(SPLASH_SOUND, at, 2.5);
        Echoes.expectEvent(SPLASH_INSTANT_SOUND, at, 2.5);
        //?}
        landingsShown++;
    }

    // ---------------------------------------------------------------- every tick

    public static void tick(ClientLevel level) {
        if (THROWN.isEmpty()) {
            return;
        }
        long now = Opt.now();
        long window = Opt.answerWindowMs();
        for (Iterator<Thrown> it = THROWN.iterator(); it.hasNext(); ) {
            Thrown thrown = it.next();
            boolean oursStuck = thrown.ours instanceof AbstractArrow arrow && !arrow.isRemoved() && ((AbstractArrowAccessor) arrow).xop$isInGround();
            if (!thrown.ours.isRemoved() && !oursStuck) {
                thrown.path.add(thrown.ours.position());
            } else if (thrown.landedAt == 0) {
                thrown.landedAt = now;
            }
            boolean done;
            if (thrown.server == null) {
                // The server never threw it (cooldown, ran out, ...), or we could not tell which one is ours.
                done = thrown.landedAt == 0 ? now - thrown.thrownAt > window : now - thrown.landedAt > window;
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
                // An arrow stays: once the server's one is stuck too, it takes over in place of ours.
                boolean serverStuck = oursStuck && thrown.server instanceof AbstractArrow serverArrow
                        && ((AbstractArrowAccessor) serverArrow).xop$isInGround();
                boolean stillFlying = thrown.landedAt != 0 && now - thrown.landedAt > window;
                done = apart || serverStuck || stillFlying;
                if (done) {
                    handOver(level, thrown, serverAt);
                }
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
        BY_OUR_ID.clear();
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
        BY_OUR_ID.remove(thrown.ours.getId());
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
