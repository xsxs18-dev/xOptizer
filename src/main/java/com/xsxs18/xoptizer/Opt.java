package com.xsxs18.xoptizer;

import com.xsxs18.xoptizer.config.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;

import java.util.function.Predicate;

/**
 * Which optimizers are on right now, plus the timing the server answers with.
 */
public final class Opt {
    public static final Predicate<Config> CRYSTALS = c -> c.crystals;
    public static final Predicate<Config> ANCHORS = c -> c.anchors;
    public static final Predicate<Config> FOOD = c -> c.food;
    public static final Predicate<Config> CROSSBOWS = c -> c.crossbows;
    public static final Predicate<Config> BOWS = c -> c.bows;
    public static final Predicate<Config> PEARLS = c -> c.pearls;
    public static final Predicate<Config> WIND_CHARGES = c -> c.windCharges;
    public static final Predicate<Config> MACES = c -> c.maces;
    public static final Predicate<Config> SPEARS = c -> c.spears;

    private Opt() {
    }

    public static boolean on(Predicate<Config> feature) {
        Config config = Config.get();
        if (!config.enabled || !feature.test(config)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        // On your own world the server answers within the same tick, there is nothing to win.
        return config.singleplayer || !mc.hasSingleplayerServer();
    }

    /** Round trip to the server in milliseconds, as the server reports it in the tab list. */
    public static int ping() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientPacketListener connection = mc.getConnection();
        if (player == null || connection == null) {
            return 0;
        }
        PlayerInfo info = connection.getPlayerInfo(player.getUUID());
        return info == null ? 0 : Math.max(0, info.getLatency());
    }

    /**
     * How long to wait for the server to answer something we already did on our side. Generous on purpose: a late
     * answer that is no longer expected gets applied as if it came from the server alone, which is the safe side.
     */
    public static long answerWindowMs() {
        return Math.clamp(2L * ping() + 300L, 450L, 2500L);
    }

    public static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
