package com.xsxs18.xoptizer.feature;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.sync.Echoes;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Crossbows.
 * <p>
 * Vanilla loads a crossbow on the server only, so you see it loaded a round trip after it really is, and after a shot
 * it stays loaded on your side until the server tells you otherwise, which holds up the next reload. Here loading and
 * emptying happen on your side at the same moment the server does them, with their sounds. The server still fires the
 * arrows. Its late copies of the crossbow are held back while yours is ahead, and applied as soon as they are the
 * newest thing the server said.
 */
public final class Crossbows {
    private record Predicted(boolean loaded, long at) {
    }

    private static final CrossbowItem.ChargingSounds DEFAULT_SOUNDS = new CrossbowItem.ChargingSounds(
            Optional.of(SoundEvents.CROSSBOW_LOADING_START), Optional.of(SoundEvents.CROSSBOW_LOADING_MIDDLE), Optional.of(SoundEvents.CROSSBOW_LOADING_END));

    private static final Int2ObjectMap<ArrayDeque<Predicted>> PREDICTED = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectMap<ItemStack> HELD_BACK = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectMap<ItemStack> BEFORE_CONTENT = new Int2ObjectOpenHashMap<>();
    private static int ticks;
    private static int loadedAt = Integer.MIN_VALUE / 2;

    /** Read by the in-game test. */
    public static int heldBack;

    private static boolean startSound;
    private static boolean midSound;
    private static boolean shooting;

    private Crossbows() {
    }

    /** CrossbowItem.onUseTick on our side, every tick while you hold right click. */
    public static void useTick(LocalPlayer player, ItemStack crossbow, int ticksRemaining) {
        if (!Opt.on(Opt.CROSSBOWS)) {
            return;
        }
        float progress = (float) (crossbow.getUseDuration(player) - ticksRemaining) / CrossbowItem.getChargeDuration(crossbow, player);
        CrossbowItem.ChargingSounds sounds = EnchantmentHelper.pickHighestLevel(crossbow, EnchantmentEffectComponents.CROSSBOW_CHARGING_SOUNDS).orElse(DEFAULT_SOUNDS);
        if (progress < 0.2F) {
            startSound = false;
            midSound = false;
        }
        if (progress >= 0.2F && !startSound) {
            startSound = true;
            sounds.start().ifPresent(sound -> play(player, sound, 0.5F, 1.0F));
        }
        if (progress >= 0.5F && !midSound) {
            midSound = true;
            sounds.mid().ifPresent(sound -> play(player, sound, 0.5F, 1.0F));
        }
        if (progress >= 1.0F && !CrossbowItem.isCharged(crossbow)) {
            ItemStack ammo = player.getProjectile(crossbow);
            if (ammo.isEmpty()) {
                return;
            }
            List<ItemStack> loaded = new ArrayList<>();
            for (int i = 0; i < projectileCount(crossbow); i++) {
                loaded.add(ammo.copyWithCount(1));
            }
            crossbow.set(DataComponents.CHARGED_PROJECTILES, loadedOf(loaded));
            predict(player, true);
            loadedAt = ticks;
            RandomSource random = player.getRandom();
            sounds.end().ifPresent(sound -> play(player, sound, 1.0F, 1.0F / (random.nextFloat() * 0.5F + 1.0F) + 0.2F));
        }
    }

    /** Start of CrossbowItem.use on our side. */
    public static void beforeUse(LocalPlayer player, InteractionHand hand) {
        shooting = Opt.on(Opt.CROSSBOWS) && CrossbowItem.isCharged(player.getItemInHand(hand));
    }

    /** End of CrossbowItem.use: if it was loaded, this click fired it. */
    public static void afterUse(LocalPlayer player, InteractionHand hand) {
        if (!shooting) {
            return;
        }
        shooting = false;
        ItemStack crossbow = player.getItemInHand(hand);
        ChargedProjectiles charged = crossbow.get(DataComponents.CHARGED_PROJECTILES);
        if (charged == null || charged.isEmpty()) {
            return;
        }
        List<ItemStack> loaded = chargedItems(charged);
        int shots = loaded.size();
        Projectiles.arrowsShot(player, crossbow, loaded, 3.15F, true, true);
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        predict(hand == InteractionHand.MAIN_HAND ? mainHandSlot(player) : InventoryMenu.SHIELD_SLOT, false);
        RandomSource random = player.getRandom();
        for (int i = 0; i < shots; i++) {
            float pitch = i == 0 ? 1.0F : 1.0F / (random.nextFloat() * 0.5F + 1.8F) + ((i & 1) == 1 ? 0.63F : 0.43F);
            play(player, SoundEvents.CROSSBOW_SHOOT, 1.0F, pitch);
        }
    }

    /**
     * A crossbow in our inventory the server sent. True means it is behind what already happened on our side and is
     * held back for now.
     */
    public static boolean holdBack(int containerId, int slot, ItemStack incoming) {
        if (containerId != 0 || PREDICTED.isEmpty() || !PREDICTED.containsKey(slot)) {
            return false;
        }
        return serverSays(slot, incoming);
    }

    /**
     * After a shot the server sends the whole inventory instead of one slot. Vanilla applies it; a crossbow we are
     * still ahead on is then put back the way we had it.
     */
    public static void beforeContent(int containerId, LocalPlayer player) {
        BEFORE_CONTENT.clear();
        if (containerId != 0 || PREDICTED.isEmpty()) {
            return;
        }
        for (int slot : PREDICTED.keySet()) {
            BEFORE_CONTENT.put(slot, player.inventoryMenu.getSlot(slot).getItem().copy());
        }
    }

    public static void afterContent(List<ItemStack> items, LocalPlayer player) {
        if (BEFORE_CONTENT.isEmpty()) {
            return;
        }
        for (Int2ObjectMap.Entry<ItemStack> ours : BEFORE_CONTENT.int2ObjectEntrySet()) {
            int slot = ours.getIntKey();
            if (slot < items.size() && PREDICTED.containsKey(slot) && serverSays(slot, items.get(slot))) {
                player.inventoryMenu.getSlot(slot).set(ours.getValue());
            }
        }
        BEFORE_CONTENT.clear();
    }

    /**
     * Letting go right after the crossbow loaded on our side: the server counts the same ticks but can be a tick
     * behind, and a release it sees first would leave its crossbow empty. One more tick of holding settles that.
     */
    public static boolean holdRelease(LocalPlayer player) {
        return ticks - loadedAt < 2 && player.isUsingItem() && player.getUseItem().getItem() instanceof CrossbowItem && Opt.on(Opt.CROSSBOWS);
    }

    /** The server's word on a crossbow slot. True: we are still ahead of it, so ours stays for now. */
    private static boolean serverSays(int slot, ItemStack incoming) {
        ArrayDeque<Predicted> queue = PREDICTED.get(slot);
        if (!(incoming.getItem() instanceof CrossbowItem)) {
            forget(slot);
            return false;
        }
        dropOld(queue);
        boolean loaded = CrossbowItem.isCharged(incoming);
        int match = 0;
        for (Predicted p : queue) {
            if (p.loaded == loaded) {
                break;
            }
            match++;
        }
        if (match < queue.size()) {
            for (int i = 0; i <= match; i++) {
                queue.removeFirst();
            }
        }
        if (queue.isEmpty()) {
            forget(slot);
            return false;
        }
        HELD_BACK.put(slot, incoming.copy());
        heldBack++;
        return true;
    }

    /** Predictions the server never answered expire; whatever it said last then counts. */
    public static void tick(LocalPlayer player) {
        ticks++;
        if (PREDICTED.isEmpty()) {
            return;
        }
        for (int slot : PREDICTED.keySet().toIntArray()) {
            ArrayDeque<Predicted> queue = PREDICTED.get(slot);
            dropOld(queue);
            if (queue.isEmpty()) {
                ItemStack server = HELD_BACK.get(slot);
                if (server != null) {
                    player.inventoryMenu.getSlot(slot).set(server);
                }
                forget(slot);
            }
        }
    }

    public static void reset() {
        PREDICTED.clear();
        HELD_BACK.clear();
        BEFORE_CONTENT.clear();
        loadedAt = Integer.MIN_VALUE / 2;
        startSound = false;
        midSound = false;
        shooting = false;
    }

    private static void predict(LocalPlayer player, boolean loaded) {
        InteractionHand hand = player.getUsedItemHand();
        predict(hand == InteractionHand.MAIN_HAND ? mainHandSlot(player) : InventoryMenu.SHIELD_SLOT, loaded);
    }

    private static void predict(int slot, boolean loaded) {
        PREDICTED.computeIfAbsent(slot, s -> new ArrayDeque<>()).addLast(new Predicted(loaded, Opt.now()));
    }

    private static void forget(int slot) {
        PREDICTED.remove(slot);
        HELD_BACK.remove(slot);
    }

    private static void dropOld(ArrayDeque<Predicted> queue) {
        long oldest = Opt.now() - Opt.answerWindowMs();
        while (!queue.isEmpty() && queue.peekFirst().at < oldest) {
            queue.removeFirst();
        }
    }

    private static int mainHandSlot(LocalPlayer player) {
        return InventoryMenu.USE_ROW_SLOT_START + player.getInventory().getSelectedSlot();
    }

    /** Multishot fires three; the server's copy of the crossbow fixes the count if an enchantment does it differently. */
    private static int projectileCount(ItemStack crossbow) {
        return EnchantmentHelper.has(crossbow, EnchantmentEffectComponents.PROJECTILE_COUNT) ? 3 : 1;
    }

    private static ChargedProjectiles loadedOf(List<ItemStack> items) {
        //? if >=26.1 {
        return ChargedProjectiles.ofNonEmpty(items);
        //?} else {
        /*return ChargedProjectiles.of(items);*/
        //?}
    }

    private static List<ItemStack> chargedItems(ChargedProjectiles charged) {
        //? if >=26.3 {
        return charged.itemCopies().toList();
        //?} else if >=26.1 {
        /*return charged.itemCopies();
        *///?} else {
        /*return charged.getItems();
        *///?}
    }

    private static void play(LocalPlayer player, Holder<SoundEvent> sound, float volume, float pitch) {
        play(player, sound.value(), volume, pitch);
    }

    private static void play(LocalPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
        Echoes.expectSound(sound, player.position(), 4.0);
    }
}
