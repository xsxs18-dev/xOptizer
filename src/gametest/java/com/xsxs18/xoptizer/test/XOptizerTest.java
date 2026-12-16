package com.xsxs18.xoptizer.test;

import com.xsxs18.xoptizer.config.ConfigScreen;
import com.xsxs18.xoptizer.feature.Anchors;
import com.xsxs18.xoptizer.feature.Crossbows;
import com.xsxs18.xoptizer.feature.Crystals;
import com.xsxs18.xoptizer.feature.Food;
import com.xsxs18.xoptizer.feature.Projectiles;
import com.xsxs18.xoptizer.feature.Totems;
import com.xsxs18.xoptizer.sync.Echoes;
import com.xsxs18.xoptizer.sync.UseSync;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.List;
import java.util.Properties;

/**
 * Plays every optimizer against a real dedicated server with 150 ms of ping and checks the outcome on both sides.
 * Ends with "XOPTIZER TEST PASSED" in the log, or an AssertionError.
 */
public class XOptizerTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("xoptizer-test");
    private static final int PING = 150;
    private static final int Y = 100;

    private ClientGameTestContext ctx;
    private TestDedicatedServerContext server;
    private String name;

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        // Every mixin target, loaded now: a mixin that does not fit this Minecraft version fails here, not in a match.
        MixinEnvironment.getCurrentEnvironment().audit();

        Properties props = new Properties();
        props.setProperty("spawn-protection", "0");
        props.setProperty("difficulty", "peaceful");
        props.setProperty("view-distance", "6");
        try (TestDedicatedServerContext s = ctx.worldBuilder().createServer(props)) {
            server = s;
            try (var connection = s.connect()) {
                ctx.waitFor(mc -> mc.player != null && mc.level != null && mc.level.hasChunkAt(mc.player.blockPosition()), 1200);
                ctx.waitTicks(40);
                name = ctx.computeOnClient(mc -> mc.player.getName().getString());
                cmd("time set day");
                cmd("weather clear");
                cmd("gamemode survival " + name);
                cmd("fill -24 " + Y + " -24 24 " + Y + " 24 minecraft:obsidian");
                cmd("fill -24 " + (Y + 1) + " -24 24 " + (Y + 12) + " 24 minecraft:air");
                cmd("effect give " + name + " minecraft:resistance infinite 255 true");
                cmd("effect give " + name + " minecraft:fire_resistance infinite 0 true");
                ctx.runOnClient(mc -> Lag.add(mc.getConnection().getConnection(), PING));
                home();

                crystals();
                anchors();
                totems();
                food();
                crossbow();
                bow();
                quickBowTap();
                pearl();
                windCharge();
                splashing(Items.EXPERIENCE_BOTTLE, "experience bottle", ThrownExperienceBottle.class);
                splashing(Items.SPLASH_POTION, "splash potion", ThrownSplashPotion.class);
                splashing(Items.SNOWBALL, "snowball", Snowball.class);
                arrows(false);
                arrows(true);
                mace();
                spear();

                // How the ghost anchor looks, next to a real anchor.
                cmd("setblock 2 " + (Y + 1) + " 3 minecraft:respawn_anchor[charges=2]");
                ctx.runOnClient(mc -> {
                    mc.level.setBlock(new BlockPos(0, Y + 1, 3), Anchors.ghost().defaultBlockState(), 11);
                    mc.player.setYRot(0.0F);
                    mc.player.setXRot(35.0F);
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("xoptizer-ghost-anchor");
                ctx.runOnClient(mc -> mc.level.setBlock(new BlockPos(0, Y + 1, 3), Blocks.AIR.defaultBlockState(), 11));
                cmd("setblock 2 " + (Y + 1) + " 3 minecraft:air");

                ctx.setScreen(() -> new ConfigScreen(null));
                ctx.waitTicks(5);
                ctx.takeScreenshot("xoptizer-settings");
                ctx.setScreen(() -> null);
            }
        }
        LOG.info("XOPTIZER TEST PASSED");
    }

    // ------------------------------------------------------------------ crystals

    private void crystals() {
        give(Items.END_CRYSTAL, 8);
        cmd("summon minecraft:end_crystal 2.5 " + (Y + 1) + " 0.5 {ShowBottom:0b}");
        int first = waitForCrystal(2.5, 0.5);
        boolean[] result = ctx.computeOnClient(mc -> {
            EndCrystal crystal = (EndCrystal) mc.level.getEntity(first);
            mc.gameMode.attack(mc.player, crystal);
            boolean hidden = Crystals.isHidden(crystal);
            for (Entity drawn : mc.level.entitiesForRendering()) {
                hidden &= drawn != crystal;
            }
            // The next crystal right away, while the old one is still in our world.
            BlockHitResult top = new BlockHitResult(new Vec3(2.5, Y + 1, 0.5), Direction.UP, new BlockPos(2, Y, 0), false);
            InteractionResult placed = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
            return new boolean[]{hidden, crystal.isRemoved(), placed.consumesAction()};
        });
        check(result[0], "hit crystal is hidden at once, also from the list renderers draw from");
        check(!result[1], "hit crystal is only hidden, the server removes it");
        check(result[2], "next crystal can be placed while the old one waits for the server");
        ctx.waitTicks(20);
        int onServer = server.computeOnServer(s -> crystalsAt(s, 2.5, 0.5).size());
        check(onServer == 1, "server has exactly the new crystal, has " + onServer);
        boolean oldGone = ctx.computeOnClient(mc -> mc.level.getEntity(first) == null);
        check(oldGone, "server removed the old crystal on our side too");
        int second = waitForCrystal(2.5, 0.5);
        check(second != first, "the new crystal arrived");
        LOG.info("XOPTIZER crystal: hidden on hit, next one placed at once");

        // Weakness: the hit does no damage, nothing may be hidden.
        cmd("effect give " + name + " minecraft:weakness 30 255 true");
        ctx.waitTicks(10);
        boolean hiddenWeak = ctx.computeOnClient(mc -> {
            Entity crystal = mc.level.getEntity(second);
            mc.gameMode.attack(mc.player, crystal);
            return Crystals.isHidden(crystal);
        });
        check(!hiddenWeak, "with weakness the crystal stays");
        cmd("effect clear " + name + " minecraft:weakness");
        cmd("kill @e[type=minecraft:end_crystal]");
        ctx.waitTicks(10);

        // A crystal the server does not break comes back.
        cmd("summon minecraft:end_crystal -1.5 " + (Y + 1) + " 1.5 {ShowBottom:0b,Invulnerable:1b}");
        int tough = waitForCrystal(-1.5, 1.5);
        boolean hiddenTough = ctx.computeOnClient(mc -> {
            Entity crystal = mc.level.getEntity(tough);
            mc.gameMode.attack(mc.player, crystal);
            return Crystals.isHidden(crystal);
        });
        check(hiddenTough, "unbreakable crystal is hidden first, like any other");
        int back = ctx.waitFor(mc -> {
            Entity crystal = mc.level.getEntity(tough);
            return crystal != null && !Crystals.isHidden(crystal);
        }, 80);
        LOG.info("XOPTIZER crystal: the server kept it, shown again after {} ticks", back);
        cmd("kill @e[type=minecraft:end_crystal]");
        clearInventory();
    }

    // ------------------------------------------------------------------ anchors

    private void anchors() {
        BlockPos pos = new BlockPos(0, Y + 1, 2);
        give(Items.RESPAWN_ANCHOR, 4);
        cmd("setblock 0 " + (Y + 1) + " 2 minecraft:respawn_anchor[charges=2]");
        ctx.waitFor(mc -> mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR), 100);
        int shownEarly = Anchors.explosionsShownEarly;
        int serverBooms = Echoes.droppedExplosions;
        boolean[] result = ctx.computeOnClient(mc -> {
            BlockHitResult top = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
            BlockState now = mc.level.getBlockState(pos);
            boolean ghost = now.is(Anchors.ghost())
                    && !now.getShape(mc.level, pos).isEmpty()
                    && now.getCollisionShape(mc.level, pos).isEmpty();
            // A left click on the ghost must not start mining it (that would hold up the next right click).
            boolean mining = mc.gameMode.startDestroyBlock(pos, Direction.UP) || mc.gameMode.isDestroying();
            // Click the same spot again with an anchor: it must take the ghost's place.
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
            boolean replaced = mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR);
            return new boolean[]{ghost, replaced, !mining};
        });
        check(result[0], "blown up anchor turns into the ghost anchor at once: full outline, no collision");
        check(result[2], "a left click on the ghost does not start mining it");
        check(Anchors.explosionsShownEarly == shownEarly + 1, "the explosion is shown at the click");
        check(result[1], "the next anchor goes into the same spot right away");
        ctx.waitTicks(20);
        BlockState onServer = server.computeOnServer(s -> s.overworld().getBlockState(pos));
        check(onServer.is(Blocks.RESPAWN_ANCHOR) && onServer.getValue(RespawnAnchorBlock.CHARGE) == 0,
                "server blew the old anchor up and placed the new one in its spot, has " + onServer);
        BlockState onClient = ctx.computeOnClient(mc -> mc.level.getBlockState(pos));
        check(onClient.equals(onServer), "client and server agree on the anchor, client " + onClient);
        check(Echoes.droppedExplosions == serverBooms + 1, "the server's explosion did not bang a second time");

        // Glowstone: charged on our side, sound right away, the server's copy of the sound is left out.
        give(Items.GLOWSTONE, 4);
        int sounds = Echoes.droppedSounds;
        ctx.runOnClient(mc -> {
            BlockHitResult top = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
        });
        ctx.waitTicks(15);
        check(Echoes.droppedSounds > sounds, "server's charge sound was recognised as ours");
        LOG.info("XOPTIZER anchor: ghost anchor and bang at once, new anchor in the same spot, charge sound early");
        cmd("setblock 0 " + (Y + 1) + " 2 minecraft:air");
        clearInventory();
    }

    // ------------------------------------------------------------------ totems

    private void totems() {
        home();
        give(Items.TOTEM_OF_UNDYING, 1);
        int shown = Totems.swapsShown;
        ctx.getInput().pressKey(o -> o.keySwapOffhand);
        int ticks = ctx.waitFor(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING), 10);
        check(Totems.swapsShown == shown + 1, "the swap was shown on our side");
        // The server's answer takes a round trip (3 ticks here); ours shows on the tick the key is handled.
        check(ticks <= 1, "totem in the offhand after " + ticks + " ticks");
        ctx.waitTicks(10);
        boolean serverOffhand = server.computeOnServer(s -> player(s).getOffhandItem().is(Items.TOTEM_OF_UNDYING) && player(s).getMainHandItem().isEmpty());
        boolean clientOffhand = ctx.computeOnClient(mc -> mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && mc.player.getMainHandItem().isEmpty());
        check(serverOffhand && clientOffhand, "both sides agree on the swap");
        LOG.info("XOPTIZER totem: swapped into the offhand after {} ticks", ticks);

        // A ghost totem: in a hotbar slot on our screen only. A pop has to clear it up.
        ctx.runOnClient(mc -> mc.player.getInventory().setItem(3, new ItemStack(Items.TOTEM_OF_UNDYING)));
        cmd("effect clear " + name + " minecraft:resistance");
        ctx.waitTicks(5);
        int resyncs = Totems.resyncs;
        cmd("damage " + name + " 100 minecraft:generic");
        ctx.waitFor(mc -> Totems.resyncs > resyncs, 60);
        ctx.waitTicks(10);
        boolean ghostGone = ctx.computeOnClient(mc -> mc.player.getInventory().getItem(3).isEmpty());
        boolean popped = server.computeOnServer(s -> player(s).isAlive() && player(s).getOffhandItem().isEmpty());
        check(popped, "the totem saved us on the server");
        check(ghostGone, "the ghost totem was cleared after the pop");
        LOG.info("XOPTIZER totem: anti-ghost cleared a totem only our screen had");
        cmd("effect give " + name + " minecraft:resistance infinite 255 true");
        cmd("effect give " + name + " minecraft:instant_health 1 10 true");
        clearInventory();
    }

    // ------------------------------------------------------------------ food

    private void food() {
        give(Items.GOLDEN_APPLE, 4);
        cmd("effect clear " + name + " minecraft:absorption");
        int finished = Food.finishedEarly;
        int confirmed = Food.confirmed;
        long start = tick();
        ctx.getInput().holdKey(o -> o.keyUse);
        ctx.waitFor(mc -> Food.finishedEarly > finished, 60);
        long firstBite = tick() - start;
        ctx.waitFor(mc -> Food.finishedEarly > finished + 1, 60);
        ctx.getInput().releaseKey(o -> o.keyUse);
        long twoBites = tick() - start;
        ctx.waitTicks(20);
        check(Food.confirmed >= confirmed + 2, "server confirmed both bites, " + (Food.confirmed - confirmed));
        int clientApples = ctx.computeOnClient(mc -> count(mc.player.getInventory().getNonEquipmentItems(), Items.GOLDEN_APPLE));
        int serverApples = server.computeOnServer(s -> count(player(s).getInventory().getNonEquipmentItems(), Items.GOLDEN_APPLE));
        check(serverApples == 2 && clientApples == 2, "two apples eaten on both sides, client " + clientApples + " server " + serverApples);
        boolean absorbing = server.computeOnServer(s -> player(s).hasEffect(MobEffects.ABSORPTION));
        check(absorbing, "the server applied the apple");
        // 32 ticks a bite. Without the optimizer every bite also waits a round trip (3 ticks here).
        check(firstBite <= 34, "first bite took " + firstBite + " ticks");
        check(twoBites <= 67, "two bites took " + twoBites + " ticks");
        LOG.info("XOPTIZER food: first bite {} ticks, two bites {} ticks at {} ms ping", firstBite, twoBites, PING);
        clearInventory();
    }

    // ------------------------------------------------------------------ crossbow

    private void crossbow() {
        give(Items.ARROW, 8);
        give(Items.CROSSBOW, 1);
        int heldBack = Crossbows.heldBack;
        long start = tick();
        ctx.getInput().holdKey(o -> o.keyUse);
        ctx.waitFor(mc -> CrossbowItem.isCharged(mc.player.getMainHandItem()), 60);
        long loaded = tick() - start;
        boolean serverAtLoad = server.computeOnServer(s -> CrossbowItem.isCharged(player(s).getMainHandItem()));
        LOG.info("XOPTIZER crossbow loaded on our side after {} ticks, server loaded then: {}", loaded, serverAtLoad);
        ctx.getInput().releaseKey(o -> o.keyUse);
        ctx.waitTicks(3);
        ctx.getInput().pressKey(o -> o.keyUse);
        // The click goes through once the release did (held a tick or two right after loading).
        int shotAfter = ctx.waitFor(mc -> !CrossbowItem.isCharged(mc.player.getMainHandItem()), 6);
        LOG.info("XOPTIZER crossbow empty {} ticks after the click", shotAfter);
        // Meanwhile the server's "loaded" copy arrives late. It must not load the crossbow again on our side.
        for (int i = 0; i < 20; i++) {
            ctx.waitTick();
            boolean empty = ctx.computeOnClient(mc -> !CrossbowItem.isCharged(mc.player.getMainHandItem()));
            boolean serverLoaded = server.computeOnServer(s -> CrossbowItem.isCharged(player(s).getMainHandItem()));
            LOG.info("XOPTIZER crossbow tick {}: client empty {}, server loaded {}, held back {}", i, empty, serverLoaded, Crossbows.heldBack - heldBack);
            check(empty, "late server copy loaded the crossbow again after " + i + " ticks");
        }
        boolean serverEmpty = server.computeOnServer(s -> !CrossbowItem.isCharged(player(s).getMainHandItem()));
        check(serverEmpty, "server fired too");
        int arrows = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, new AABB(-64, 0, -64, 64, 200, 64)).size());
        check(arrows >= 1, "server shot an arrow");
        // Whether the server's "loaded" copy shows up before or after the shot depends on timing; either way the
        // crossbow above had to stay empty.
        LOG.info("XOPTIZER crossbow: server copies held back: {}", Crossbows.heldBack - heldBack);
        // charge time 25 ticks; vanilla shows it loaded a round trip later
        check(loaded <= 27, "loaded on our side after " + loaded + " ticks");
        LOG.info("XOPTIZER crossbow: loaded after {} ticks, empty at once after the shot", loaded);
        cmd("kill @e[type=minecraft:arrow]");
        clearInventory();
    }

    // ------------------------------------------------------------------ bow

    private void bow() {
        give(Items.ARROW, 8);
        give(Items.BOW, 1);
        ctx.runOnClient(mc -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(35.0F);
        });
        int sounds = Echoes.droppedSounds;
        ctx.getInput().holdKeyFor(o -> o.keyUse, 22);
        ctx.waitTicks(15);
        check(Echoes.droppedSounds > sounds, "server's shot sound was recognised as ours");
        LOG.info("XOPTIZER bow: shot sound at release");
        cmd("kill @e[type=minecraft:arrow]");
    }

    /** A tap shorter than the ping: the server's late "started drawing" must not start a draw again. */
    private void quickBowTap() {
        int kept = UseSync.echoesKept;
        ctx.getInput().holdKeyFor(o -> o.keyUse, 2);
        for (int i = 0; i < 14; i++) {
            ctx.waitTick();
            boolean using = ctx.computeOnClient(mc -> mc.player.isUsingItem());
            check(!using, "bow drew again by itself " + i + " ticks after the tap");
        }
        check(UseSync.echoesKept > kept, "the late echo was recognised");
        LOG.info("XOPTIZER bow: quick tap does not draw again");
        cmd("kill @e[type=minecraft:arrow]");
        clearInventory();
    }

    // ------------------------------------------------------------------ pearl

    private void pearl() {
        home();
        give(Items.ENDER_PEARL, 4);
        int thrown = Projectiles.thrownCount;
        int paired = Projectiles.pairedCount;
        ctx.runOnClient(mc -> {
            mc.player.setYRot(-90.0F);
            mc.player.setXRot(-20.0F);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        });
        check(Projectiles.thrownCount == thrown + 1, "our pearl flies at once");
        Vec3 before = ctx.computeOnClient(mc -> mc.player.position());
        int maxSeen = 0;
        boolean landed = false;
        for (int i = 0; i < 200 && !landed; i++) {
            ctx.waitTick();
            maxSeen = Math.max(maxSeen, ctx.computeOnClient(mc -> count(mc, net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl.class)));
            landed = ctx.computeOnClient(mc -> mc.player.position().distanceTo(before) > 4.0);
        }
        check(landed, "the server teleported us");
        check(Projectiles.pairedCount > paired, "the server's pearl was paired with ours");
        check(maxSeen == 1, "pearl drawn " + maxSeen + " times at once");
        ctx.waitTicks(10);
        check(clean(), "nothing of the pearl left over after landing");
        LOG.info("XOPTIZER pearl: ours at once, never two at a time, landed");

        // The server moves its pearl somewhere else: ours has to give way to the real one, still only one at a time.
        home();
        int handed = Projectiles.handedOver;
        ctx.runOnClient(mc -> {
            mc.player.setYRot(-90.0F);
            mc.player.setXRot(-45.0F);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        });
        int pairedNow = Projectiles.pairedCount;
        ctx.waitFor(mc -> Projectiles.pairedCount > pairedNow - 1 && Projectiles.serverHeld() > 0, 40);
        cmd("execute as @e[type=minecraft:ender_pearl] at @s run tp @s ~ ~ ~12");
        maxSeen = 0;
        for (int i = 0; i < 30; i++) {
            ctx.waitTick();
            maxSeen = Math.max(maxSeen, ctx.computeOnClient(mc -> count(mc, net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl.class)));
        }
        check(Projectiles.handedOver > handed, "ours gave way when the real pearl was moved");
        check(maxSeen == 1, "after the move the pearl was drawn " + maxSeen + " times at once");
        cmd("kill @e[type=minecraft:ender_pearl]");
        ctx.waitTicks(10);
        check(clean(), "nothing of the moved pearl left over");
        LOG.info("XOPTIZER pearl: handed over to the real one when it left our path");
        clearInventory();
        home();
    }

    private void windCharge() {
        give(Items.WIND_CHARGE, 4);
        int thrown = Projectiles.thrownCount;
        int paired = Projectiles.pairedCount;
        ctx.runOnClient(mc -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(60.0F);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        });
        check(Projectiles.thrownCount == thrown + 1, "our wind charge flies at once");
        int maxSeen = 0;
        for (int i = 0; i < 40; i++) {
            ctx.waitTick();
            maxSeen = Math.max(maxSeen, ctx.computeOnClient(mc -> count(mc, net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge.class)));
        }
        check(Projectiles.pairedCount > paired, "the server's wind charge was paired with ours");
        check(maxSeen == 1, "wind charge drawn " + maxSeen + " times at once");
        check(clean(), "nothing of the wind charge left over");
        LOG.info("XOPTIZER wind charge: ours at once, never two at a time, cleaned up");
        clearInventory();
        home();
    }

    /** Thrown things that break where they land: ours at once, one at a time, landing shown early and only once. */
    private void splashing(Item item, String what, Class<? extends Entity> kind) {
        home();
        if (item == Items.SPLASH_POTION) {
            cmd("give " + name + " minecraft:splash_potion[potion_contents={potion:\"minecraft:healing\"}] 2");
            ctx.waitFor(mc -> count(mc.player.getInventory().getNonEquipmentItems(), Items.SPLASH_POTION) >= 2, 100);
            selectHotbar(item);
        } else {
            give(item, 4);
        }
        int thrown = Projectiles.thrownCount;
        int paired = Projectiles.pairedCount;
        int landings = Projectiles.landingsShown;
        int events = Echoes.droppedEvents;
        ctx.runOnClient(mc -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(55.0F);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        });
        check(Projectiles.thrownCount == thrown + 1, what + ": ours flies at once");
        int maxSeen = 0;
        for (int i = 0; i < 40; i++) {
            ctx.waitTick();
            maxSeen = Math.max(maxSeen, ctx.computeOnClient(mc -> count(mc, kind)));
        }
        check(Projectiles.pairedCount > paired, what + ": the server's one was paired with ours");
        check(maxSeen == 1, what + ": drawn " + maxSeen + " times at once");
        check(Projectiles.landingsShown > landings, what + ": the landing showed on our side");
        if (item != Items.SNOWBALL) {
            check(Echoes.droppedEvents > events, what + ": the server's splash did not show a second time");
        }
        check(clean(), "nothing of the " + what + " left over");
        LOG.info("XOPTIZER {}: ours at once, never two at a time, landing shown early", what);
        cmd("kill @e[type=minecraft:experience_orb]");
        cmd("kill @e[type=minecraft:area_effect_cloud]");
        clearInventory();
    }

    /** Arrows from a bow, or three from a multishot crossbow: ours at once, never more than one per real arrow. */
    private void arrows(boolean multishot) {
        home();
        give(Items.ARROW, 16);
        int expected = multishot ? 3 : 1;
        if (multishot) {
            give(Items.CROSSBOW, 1);
            cmd("enchant " + name + " minecraft:multishot 1");
            ctx.waitFor(mc -> mc.player.getMainHandItem().isEnchanted(), 100);
        } else {
            give(Items.BOW, 1);
        }
        ctx.runOnClient(mc -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(30.0F);
        });
        int thrown = Projectiles.thrownCount;
        int paired = Projectiles.pairedCount;
        int handed = Projectiles.handedOver;
        if (multishot) {
            ctx.getInput().holdKey(o -> o.keyUse);
            ctx.waitFor(mc -> CrossbowItem.isCharged(mc.player.getMainHandItem()), 60);
            ctx.getInput().releaseKey(o -> o.keyUse);
            ctx.waitTicks(4);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitFor(mc -> Projectiles.thrownCount >= thrown + expected, 10);
        } else {
            ctx.getInput().holdKeyFor(o -> o.keyUse, 22);
            ctx.waitFor(mc -> Projectiles.thrownCount >= thrown + expected, 10);
        }
        String what = multishot ? "multishot crossbow" : "bow";
        check(Projectiles.thrownCount == thrown + expected, what + ": " + (Projectiles.thrownCount - thrown) + " arrows of ours");
        int maxSeen = 0;
        for (int i = 0; i < 50; i++) {
            ctx.waitTick();
            maxSeen = Math.max(maxSeen, ctx.computeOnClient(mc -> count(mc, net.minecraft.world.entity.projectile.arrow.AbstractArrow.class)));
        }
        check(Projectiles.pairedCount == paired + expected, what + ": the server's arrows were paired, " + (Projectiles.pairedCount - paired));
        check(maxSeen <= expected, what + ": " + maxSeen + " arrows drawn at once for " + expected);
        check(Projectiles.handedOver >= handed + expected, what + ": the stuck arrows are the server's now");
        int stuck = ctx.computeOnClient(mc -> count(mc, net.minecraft.world.entity.projectile.arrow.AbstractArrow.class));
        check(stuck == expected, what + ": " + stuck + " arrows stuck at the end");
        check(clean(), "nothing of the arrows left over");
        LOG.info("XOPTIZER {}: {} arrows at once, never doubled, the real ones stuck where ours did", what, expected);
        cmd("kill @e[type=minecraft:arrow]");
        clearInventory();
    }

    private void selectHotbar(Item item) {
        ctx.runOnClient(mc -> {
            List<ItemStack> items = mc.player.getInventory().getNonEquipmentItems();
            for (int i = 0; i < 9; i++) {
                if (items.get(i).is(item)) {
                    mc.player.getInventory().setSelectedSlot(i);
                    break;
                }
            }
        });
        ctx.waitTicks(3);
    }

    /** Entities of this kind in the list every renderer draws from. */
    private static int count(Minecraft mc, Class<? extends Entity> kind) {
        int n = 0;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (kind.isInstance(e) && !e.isRemoved()) {
                n++;
            }
        }
        return n;
    }

    private boolean clean() {
        return ctx.computeOnClient(mc -> {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (Projectiles.isOurs(e)) {
                    return false;
                }
            }
            return Projectiles.serverHeld() == 0;
        });
    }

    // ------------------------------------------------------------------ mace and spear

    private void mace() {
        give(Items.MACE, 1);
        cmd("summon minecraft:armor_stand 0.5 " + (Y + 1) + " -2.5");
        int stand = waitForStand();
        int sounds = Echoes.droppedSounds;
        cmd("tp " + name + " 0.5 " + (Y + 6) + " -2.5 0 90");
        ctx.waitFor(mc -> mc.player.fallDistance > 1.6 && mc.player.getY() < Y + 4.2, 100);
        ctx.runOnClient(mc -> mc.gameMode.attack(mc.player, mc.level.getEntity(stand)));
        ctx.waitTicks(15);
        check(Echoes.droppedSounds > sounds, "server's smash sound was recognised as ours");
        LOG.info("XOPTIZER mace: smash sound and dust at the hit (events left out: {})", Echoes.droppedEvents);
        cmd("kill @e[type=minecraft:armor_stand]");
        clearInventory();
        home();
    }

    private void spear() {
        Item spear = Items.IRON_SPEAR;
        give(spear, 1);
        cmd("summon minecraft:armor_stand 2.5 " + (Y + 1) + " 0.5");
        waitForStand();
        ctx.runOnClient(mc -> {
            mc.player.setYRot(-90.0F);
            mc.player.setXRot(20.0F);
        });
        ctx.waitTicks(30);
        int sounds = Echoes.droppedSounds;
        ctx.getInput().pressKey(o -> o.keyAttack);
        ctx.waitTicks(15);
        check(Echoes.droppedSounds > sounds, "server's jab hit sound was recognised as ours");
        LOG.info("XOPTIZER spear: jab hit sound at once");
        cmd("kill @e[type=minecraft:armor_stand]");
        clearInventory();
    }

    // ------------------------------------------------------------------ helpers

    private void home() {
        cmd("tp " + name + " 0.5 " + (Y + 1) + " 0.5 0 0");
        ctx.waitFor(mc -> mc.player.position().distanceTo(new Vec3(0.5, Y + 1, 0.5)) < 0.5 && mc.player.onGround(), 200);
        ctx.waitTicks(5);
    }

    private void give(Item item, int count) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
        cmd("give " + name + " " + id + " " + count);
        ctx.waitFor(mc -> count(mc.player.getInventory().getNonEquipmentItems(), item) >= count, 100);
        // first hotbar slot that holds it
        ctx.runOnClient(mc -> {
            List<ItemStack> items = mc.player.getInventory().getNonEquipmentItems();
            for (int i = 0; i < 9; i++) {
                if (items.get(i).is(item)) {
                    mc.player.getInventory().setSelectedSlot(i);
                    break;
                }
            }
        });
        ctx.waitTicks(3);
    }

    private void clearInventory() {
        cmd("clear " + name);
        ctx.waitFor(mc -> mc.player.getInventory().isEmpty(), 100);
        ctx.waitTicks(5);
    }

    private int waitForCrystal(double x, double z) {
        ctx.waitFor(mc -> !crystalsNear(mc, x, z).isEmpty(), 100);
        return ctx.computeOnClient(mc -> crystalsNear(mc, x, z).getFirst().getId());
    }

    private static List<EndCrystal> crystalsNear(Minecraft mc, double x, double z) {
        return mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(x - 0.5, Y, z - 0.5, x + 0.5, Y + 3, z + 0.5), e -> !e.isRemoved());
    }

    private static List<EndCrystal> crystalsAt(MinecraftServer s, double x, double z) {
        return s.overworld().getEntitiesOfClass(EndCrystal.class, new AABB(x - 0.5, Y, z - 0.5, x + 0.5, Y + 3, z + 0.5));
    }

    private int waitForStand() {
        ctx.waitFor(mc -> !mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(12)).isEmpty(), 100);
        return ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(12)).getFirst().getId());
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static int count(List<ItemStack> items, Item item) {
        int n = 0;
        for (ItemStack stack : items) {
            if (stack.is(item)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    private long tick() {
        return ctx.computeOnClient(mc -> mc.level.getGameTime());
    }

    private void cmd(String command) {
        server.runCommand(command);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
