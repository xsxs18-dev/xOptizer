package com.xsxs18.xoptizer.sync;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.mixin.LivingEntityAccessor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps "am I using an item" in step with what you actually did.
 * <p>
 * The server repeats every start and stop of item use back to you, one round trip late. Vanilla applies those late
 * copies as if they were new: a quick bow tap draws again, the next bite of food gets cut off, a crossbow reload stops
 * halfway. Here every start and stop you make is remembered; the server's copy of it is recognised and left out, and
 * anything the server decides on its own still goes through.
 */
public final class UseSync {
    private record Expected(boolean using, long at) {
    }

    private static final ArrayDeque<Expected> EXPECTED = new ArrayDeque<>();
    private static boolean serverUsing;
    private static boolean applyingServer;
    /** Read by the in-game test. */
    public static int echoesKept;

    private UseSync() {
    }

    /** LocalPlayer.onSyncedDataUpdated is running: starts and stops in there come from the server. */
    public static void applyingServer(boolean value) {
        applyingServer = value;
    }

    /** A start or stop of item use on our side. */
    public static void localChanged(boolean using) {
        if (!applyingServer) {
            EXPECTED.addLast(new Expected(using, Opt.now()));
            while (EXPECTED.size() > 16) {
                EXPECTED.removeFirst();
            }
        }
    }

    /** The entity data the server sent for us; returns it with our own use state put back where it is just an echo. */
    public static List<DataValue<?>> filter(LocalPlayer player, List<DataValue<?>> values) {
        int flagsId = LivingEntityAccessor.xop$livingFlags().id();
        for (int i = 0; i < values.size(); i++) {
            DataValue<?> value = values.get(i);
            if (value.id() != flagsId || !(value.value() instanceof Byte flags)) {
                continue;
            }
            boolean server = (flags & 1) != 0;
            serverUsing = server;
            dropOld();
            if (!covers(player, flags)) {
                EXPECTED.clear();
                return values;
            }
            int match = indexOf(server);
            if (match < 0) {
                // Not an answer to anything we did: the server decided this (food finished, item taken away, ...)
                EXPECTED.clear();
                return values;
            }
            for (int n = 0; n <= match; n++) {
                EXPECTED.removeFirst();
            }
            boolean local = player.isUsingItem();
            if (local == server) {
                return values;
            }
            echoesKept++;
            int keep = flags & ~3;
            if (local) {
                keep |= 1 | (player.getUsedItemHand() == InteractionHand.OFF_HAND ? 2 : 0);
            }
            List<DataValue<?>> copy = new ArrayList<>(values);
            copy.set(i, new DataValue<>(flagsId, EntityDataSerializers.BYTE, (byte) keep));
            return copy;
        }
        return values;
    }

    /**
     * Once nothing is expected any more, our state should match the last thing the server said. If we still think we
     * are using an item the server never started (it turned the click down), stop, like vanilla would have.
     */
    public static void tick(LocalPlayer player) {
        if (EXPECTED.isEmpty()) {
            return;
        }
        dropOld();
        if (EXPECTED.isEmpty() && player.isUsingItem() && !serverUsing && covers(player, (byte) 0)) {
            applyingServer = true;
            try {
                player.stopUsingItem();
            } finally {
                applyingServer = false;
            }
        }
    }

    public static void reset() {
        EXPECTED.clear();
        serverUsing = false;
        applyingServer = false;
    }

    private static void dropOld() {
        long oldest = Opt.now() - Opt.answerWindowMs();
        while (!EXPECTED.isEmpty() && EXPECTED.peekFirst().at < oldest) {
            EXPECTED.removeFirst();
        }
    }

    private static int indexOf(boolean using) {
        int i = 0;
        for (Expected e : EXPECTED) {
            if (e.using == using) {
                return i;
            }
            i++;
        }
        return -1;
    }

    private static boolean covers(LocalPlayer player, byte flags) {
        ItemStack stack = player.isUsingItem() ? player.getUseItem()
                : player.getItemInHand((flags & 2) != 0 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        return covers(stack);
    }

    public static boolean covers(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof BowItem) {
            return Opt.on(Opt.BOWS);
        }
        if (stack.getItem() instanceof CrossbowItem) {
            return Opt.on(Opt.CROSSBOWS);
        }
        if (stack.has(DataComponents.KINETIC_WEAPON)) {
            return Opt.on(Opt.SPEARS);
        }
        if (stack.has(DataComponents.CONSUMABLE)) {
            return Opt.on(Opt.FOOD);
        }
        return false;
    }
}
