package com.xsxs18.optimzer;

import com.xsxs18.optimzer.config.Config;
import com.xsxs18.optimzer.config.ConfigScreen;
import com.xsxs18.optimzer.feature.Anchors;
import com.xsxs18.optimzer.feature.Crossbows;
import com.xsxs18.optimzer.feature.Crystals;
import com.xsxs18.optimzer.feature.Food;
import com.xsxs18.optimzer.feature.Projectiles;
import com.xsxs18.optimzer.sync.Echoes;
import com.xsxs18.optimzer.sync.UseSync;
import net.fabricmc.api.ClientModInitializer;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class XsOptimzer implements ClientModInitializer {
    public static final String ID = "xsoptimzer";
    public static final Logger LOG = LoggerFactory.getLogger(ID);

    private static ClientLevel lastLevel;
    private static boolean openSettings;

    @Override
    public void onInitializeClient() {
        Config.load();
        ClientTickEvents.END_CLIENT_TICK.register(XsOptimzer::tick);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                LiteralArgumentBuilder.<FabricClientCommandSource>literal(ID).executes(c -> {
                    // The chat screen closes after the command runs, so the settings open on the next tick.
                    openSettings = true;
                    return 1;
                })));
    }

    private static void tick(Minecraft mc) {
        if (openSettings) {
            openSettings = false;
            Screens.open(new ConfigScreen(null));
        }
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            reset();
        }
        if (mc.level == null || mc.player == null) {
            return;
        }
        Crystals.tick();
        Anchors.tick(mc.level);
        Projectiles.tick();
        Crossbows.tick(mc.player);
        UseSync.tick(mc.player);
    }

    /** New world, new dimension or disconnected: nothing we predicted carries over. */
    public static void reset() {
        Crystals.reset();
        Anchors.reset();
        Projectiles.reset();
        Crossbows.reset();
        Food.reset();
        UseSync.reset();
        Echoes.clear();
    }
}
