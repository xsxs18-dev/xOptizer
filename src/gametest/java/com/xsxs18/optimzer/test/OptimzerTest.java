package com.xsxs18.optimzer.test;

import com.xsxs18.optimzer.config.ConfigScreen;
import com.xsxs18.optimzer.feature.Anchors;
import com.xsxs18.optimzer.feature.Crossbows;
import com.xsxs18.optimzer.feature.Crystals;
import com.xsxs18.optimzer.feature.Food;
import com.xsxs18.optimzer.feature.Projectiles;
import com.xsxs18.optimzer.sync.Echoes;
import com.xsxs18.optimzer.sync.UseSync;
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
 * Ends with "XSOPTIMZER TEST PASSED" in the log, or an AssertionError.
 */
public class OptimzerTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("xsoptimzer-test");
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
                food();
                crossbow();
                bow();
                quickBowTap();
                pearl();
                windCharge();
                mace();
                spear();

                ctx.setScreen(() -> new ConfigScreen(null));
                ctx.waitTicks(5);
                ctx.takeScreenshot("xsoptimzer-settings");
                ctx.setScreen(() -> null);
            }
        }
        LOG.info("XSOPTIMZER TEST PASSED");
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
            // The next crystal right away, while the old one is still in our world.
            BlockHitResult top = new BlockHitResult(new Vec3(2.5, Y + 1, 0.5), Direction.UP, new BlockPos(2, Y, 0), false);
            InteractionResult placed = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
            return new boolean[]{hidden, crystal.isRemoved(), placed.consumesAction()};
        });
        check(result[0], "hit crystal is hidden at once");
        check(!result[1], "hit crystal is only hidden, the server removes it");
        check(result[2], "next crystal can be placed while the old one waits for the server");
        ctx.waitTicks(20);
        int onServer = server.computeOnServer(s -> crystalsAt(s, 2.5, 0.5).size());
        check(onServer == 1, "server has exactly the new crystal, has " + onServer);
        boolean oldGone = ctx.computeOnClient(mc -> mc.level.getEntity(first) == null);
        check(oldGone, "server removed the old crystal on our side too");
        int second = waitForCrystal(2.5, 0.5);
        check(second != first, "the new crystal arrived");
        LOG.info("XSOPTIMZER crystal: hidden on hit, next one placed at once");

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
        LOG.info("XSOPTIMZER crystal: the server kept it, shown again after {} ticks", back);
        cmd("kill @e[type=minecraft:end_crystal]");
        clearInventory();
    }

    // ------------------------------------------------------------------ anchors

    private void anchors() {
        BlockPos pos = new BlockPos(0, Y + 1, 2);
        give(Items.RESPAWN_ANCHOR, 4);
        cmd("setblock 0 " + (Y + 1) + " 2 minecraft:respawn_anchor[charges=2]");
        ctx.waitFor(mc -> mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR), 100);
        boolean[] result = ctx.computeOnClient(mc -> {
            BlockHitResult top = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
            BlockState now = mc.level.getBlockState(pos);
            boolean standIn = now.is(Blocks.LIGHT) && Anchors.isStandIn(mc.level, pos) && !now.getShape(mc.level, pos).isEmpty();
            // Click the same spot again with an anchor: it must take the old one's place.
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
            boolean replaced = mc.level.getBlockState(pos).is(Blocks.RESPAWN_ANCHOR);
            return new boolean[]{standIn, replaced};
        });
        check(result[0], "blown up anchor is swapped for the clickable stand-in at once");
        check(result[1], "the next anchor goes into the same spot right away");
        ctx.waitTicks(20);
        BlockState onServer = server.computeOnServer(s -> s.overworld().getBlockState(pos));
        check(onServer.is(Blocks.RESPAWN_ANCHOR) && onServer.getValue(RespawnAnchorBlock.CHARGE) == 0,
                "server blew the old anchor up and placed the new one in its spot, has " + onServer);
        BlockState onClient = ctx.computeOnClient(mc -> mc.level.getBlockState(pos));
        check(onClient.equals(onServer), "client and server agree on the anchor, client " + onClient);

        // Glowstone: charged on our side, sound right away, the server's copy of the sound is left out.
        give(Items.GLOWSTONE, 4);
        int sounds = Echoes.droppedSounds;
        ctx.runOnClient(mc -> {
            BlockHitResult top = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, top);
        });
        ctx.waitTicks(15);
        check(Echoes.droppedSounds > sounds, "server's charge sound was recognised as ours");
        LOG.info("XSOPTIMZER anchor: stand-in at once, new anchor in the same spot, charge sound early");
        cmd("setblock 0 " + (Y + 1) + " 2 minecraft:air");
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
        LOG.info("XSOPTIMZER food: first bite {} ticks, two bites {} ticks at {} ms ping", firstBite, twoBites, PING);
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
        LOG.info("XSOPTIMZER crossbow loaded on our side after {} ticks, server loaded then: {}", loaded, serverAtLoad);
        ctx.getInput().releaseKey(o -> o.keyUse);
        ctx.waitTicks(3);
        ctx.getInput().pressKey(o -> o.keyUse);
        // The click goes through once the release did (held a tick or two right after loading).
        int shotAfter = ctx.waitFor(mc -> !CrossbowItem.isCharged(mc.player.getMainHandItem()), 6);
        LOG.info("XSOPTIMZER crossbow empty {} ticks after the click", shotAfter);
        // Meanwhile the server's "loaded" copy arrives late. It must not load the crossbow again on our side.
        for (int i = 0; i < 20; i++) {
            ctx.waitTick();
            boolean empty = ctx.computeOnClient(mc -> !CrossbowItem.isCharged(mc.player.getMainHandItem()));
            boolean serverLoaded = server.computeOnServer(s -> CrossbowItem.isCharged(player(s).getMainHandItem()));
            LOG.info("XSOPTIMZER crossbow tick {}: client empty {}, server loaded {}, held back {}", i, empty, serverLoaded, Crossbows.heldBack - heldBack);
            check(empty, "late server copy loaded the crossbow again after " + i + " ticks");
        }
        boolean serverEmpty = server.computeOnServer(s -> !CrossbowItem.isCharged(player(s).getMainHandItem()));
        check(serverEmpty, "server fired too");
        int arrows = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, new AABB(-64, 0, -64, 64, 200, 64)).size());
        check(arrows >= 1, "server shot an arrow");
        // Whether the server's "loaded" copy shows up before or after the shot depends on timing; either way the
        // crossbow above had to stay empty.
        LOG.info("XSOPTIMZER crossbow: server copies held back: {}", Crossbows.heldBack - heldBack);
        // charge time 25 ticks; vanilla shows it loaded a round trip later
        check(loaded <= 27, "loaded on our side after " + loaded + " ticks");
        LOG.info("XSOPTIMZER crossbow: loaded after {} ticks, empty at once after the shot", loaded);
        cmd("kill @e[type=minecraft:arrow]");
        clearInventory();
    }

    // ------------------------------------------------------------------ bow

    private void bow() {
        give(Items.ARROW, 8);
        give(Items.BOW, 1);
        int sounds = Echoes.droppedSounds;
        ctx.getInput().holdKeyFor(o -> o.keyUse, 22);
        ctx.waitTicks(15);
        check(Echoes.droppedSounds > sounds, "server's shot sound was recognised as ours");
        LOG.info("XSOPTIMZER bow: shot sound at release");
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
        LOG.info("XSOPTIMZER bow: quick tap does not draw again");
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
        int seenHidden = ctx.waitFor(mc -> Projectiles.pairedCount > paired, 40);
        Vec3 before = ctx.computeOnClient(mc -> mc.player.position());
        ctx.waitFor(mc -> mc.player.position().distanceTo(before) > 4.0, 200);
        ctx.waitTicks(10);
        boolean clean = ctx.computeOnClient(mc -> {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (Projectiles.isOurs(e) || Projectiles.isHiddenServerCopy(e)) {
                    return false;
                }
            }
            return true;
        });
        check(clean, "nothing of the pearl left over after landing");
        LOG.info("XSOPTIMZER pearl: ours at once, server pearl paired after {} ticks, landed", seenHidden);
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
        ctx.waitFor(mc -> Projectiles.pairedCount > paired, 40);
        ctx.waitTicks(30);
        boolean clean = ctx.computeOnClient(mc -> {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (Projectiles.isOurs(e) || Projectiles.isHiddenServerCopy(e)) {
                    return false;
                }
            }
            return true;
        });
        check(clean, "nothing of the wind charge left over");
        LOG.info("XSOPTIMZER wind charge: ours at once, paired, cleaned up");
        clearInventory();
        home();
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
        LOG.info("XSOPTIMZER mace: smash sound and dust at the hit (events left out: {})", Echoes.droppedEvents);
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
        LOG.info("XSOPTIMZER spear: jab hit sound at once");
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
