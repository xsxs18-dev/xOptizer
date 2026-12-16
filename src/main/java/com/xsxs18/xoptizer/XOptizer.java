package com.xsxs18.xoptizer;

import com.xsxs18.xoptizer.config.Config;
import com.xsxs18.xoptizer.config.ConfigScreen;
import com.xsxs18.xoptizer.feature.Anchors;
import com.xsxs18.xoptizer.feature.Crossbows;
import com.xsxs18.xoptizer.feature.Crystals;
import com.xsxs18.xoptizer.feature.Food;
import com.xsxs18.xoptizer.feature.Projectiles;
import com.xsxs18.xoptizer.feature.Totems;
import com.xsxs18.xoptizer.sync.Echoes;
import com.xsxs18.xoptizer.sync.UseSync;
import net.fabricmc.api.ClientModInitializer;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class XOptizer implements ClientModInitializer {
    public static final String ID = "xoptizer";
    public static final Logger LOG = LoggerFactory.getLogger(ID);

    private static ClientLevel lastLevel;
    private static boolean openSettings;

    @Override
    public void onInitializeClient() {
        Config.load();
        Anchors.register();
        ClientTickEvents.END_CLIENT_TICK.register(XOptizer::tick);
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
        Projectiles.tick(mc.level);
        Crossbows.tick(mc.player);
        UseSync.tick(mc.player);
        Totems.tick(mc.player);
    }

    /** New world, new dimension or disconnected: nothing we predicted carries over. */
    public static void reset() {
        Crystals.reset();
        Anchors.reset();
        Projectiles.reset();
        Crossbows.reset();
        Food.reset();
        Totems.reset();
        UseSync.reset();
        Echoes.clear();
    }
}
