package com.xsxs18.xoptizer.feature;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.config.Config;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Totems of undying.
 * <p>
 * Swapping hands (F by default) is not shown in vanilla until the server answers, so re-totoming after a pop costs your
 * whole ping. Here the swap shows the moment you press the key, exactly the way the server is about to do it; the
 * server's answer then only confirms it.
 * <p>
 * Anti-ghost: after a pop or a swap, the server is asked to send the whole inventory again. A totem your screen still
 * shows but the server no longer has (a ghost totem) is gone a moment later, instead of whenever the inventory next
 * gets corrected. The request is an empty click outside the inventory that changes nothing.
 */
public final class Totems {
    private static int ticks;
    private static int lastResync = Integer.MIN_VALUE / 2;
    private static int resyncAt = -1;
    /** Read by the in-game test. */
    public static int swapsShown;
    public static int resyncs;

    private Totems() {
    }

    /** Every packet on its way to the server passes here. */
    public static void sending(Packet<?> packet) {
        if (packet instanceof ServerboundPlayerActionPacket action
                && action.getAction() == ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) {
            swapRequested();
        }
    }

    private static void swapRequested() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator() || !Opt.on(Opt.TOTEMS)) {
            return;
        }
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (!main.is(Items.TOTEM_OF_UNDYING) && !off.is(Items.TOTEM_OF_UNDYING)) {
            return;
        }
        // What the server does with this request, in the same order.
        player.setItemInHand(InteractionHand.OFF_HAND, main);
        player.setItemInHand(InteractionHand.MAIN_HAND, off);
        player.stopUsingItem();
        swapsShown++;
        antiGhostSoon();
    }

    /** A totem just saved us. */
    public static void popped() {
        if (Opt.on(Opt.TOTEMS)) {
            antiGhostSoon();
        }
    }

    private static void antiGhostSoon() {
        if (Config.get().totemAntiGhost && resyncAt < 0) {
            resyncAt = ticks + 1;
        }
    }

    public static void tick(LocalPlayer player) {
        ticks++;
        if (resyncAt >= 0 && ticks >= resyncAt) {
            resyncAt = -1;
            resync(player);
        }
    }

    public static void reset() {
        resyncAt = -1;
    }

    private static void resync(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        AbstractContainerMenu menu = player.inventoryMenu;
        // Only with no screen open and nothing on the cursor, so the click really changes nothing.
        if (mc.getConnection() == null || player.containerMenu != menu || !menu.getCarried().isEmpty() || player.isSpectator()) {
            return;
        }
        if (ticks - lastResync < 5) {
            return;
        }
        lastResync = ticks;
        // A state id the server does not have makes it answer with the whole inventory.
        int otherState = (menu.getStateId() + 16384) & 32767;
        mc.getConnection().send(new ServerboundContainerClickPacket(menu.containerId, otherState, (short) -999, (byte) 0,
                //? if >=26.1 {
                net.minecraft.world.inventory.ContainerInput.PICKUP,
                //?} else {
                /*net.minecraft.world.inventory.ClickType.PICKUP,
                *///?}
                new Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
        resyncs++;
    }
}
