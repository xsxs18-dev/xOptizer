package com.xsxs18.optimzer.config;

import com.xsxs18.optimzer.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.Function;

/** One screen of on/off switches. Changes are saved when you leave it. */
public final class ConfigScreen extends Screen {
    private final Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);

    public ConfigScreen(Screen parent) {
        super(Component.literal("xsoptimzer"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config c = Config.get();
        layout.addTitleHeader(this.title, this.font);

        GridLayout grid = new GridLayout().columnSpacing(8).rowSpacing(4);
        GridLayout.RowHelper rows = grid.createRowHelper(2);
        rows.addChild(toggle("Optimizer", c.enabled, v -> c.enabled = v,
                "Turns everything below on or off at once."));
        rows.addChild(toggle("Singleplayer too", c.singleplayer, v -> c.singleplayer = v,
                "Your own world answers instantly, so this is off by default."));
        rows.addChild(toggle("Crystals", c.crystals, v -> c.crystals = v,
                "A crystal you break is gone right away, so the next one goes down without waiting. It comes back if the server did not break it."));
        rows.addChild(toggle("Anchors", c.anchors, v -> c.anchors = v,
                "A blown up anchor is gone right away and its spot takes your next block, even mid-air."));
        rows.addChild(toggle("Food", c.food, v -> c.food = v,
                "Finishes eating and drinking on the exact tick the server does, without waiting for its answer."));
        rows.addChild(toggle("Food: keep slowdown", c.foodKeepSlowdown, v -> c.foodKeepSlowdown = v,
                "Walk at eating speed until the server confirms the bite. Safer on servers with an anticheat."));
        rows.addChild(toggle("Crossbows", c.crossbows, v -> c.crossbows = v,
                "Loads and empties on your side right when it happens, so the next reload starts at once."));
        rows.addChild(toggle("Bows", c.bows, v -> c.bows = v,
                "The shot sounds as you let go, and quick shots no longer redraw or cut each other off."));
        rows.addChild(toggle("Ender pearls", c.pearls, v -> c.pearls = v,
                "Your pearl flies the moment you throw it. Where you land is still up to the server."));
        rows.addChild(toggle("Wind charges", c.windCharges, v -> c.windCharges = v,
                "Your wind charge flies the moment you throw it. The burst and knockback still come from the server."));
        rows.addChild(toggle("Maces", c.maces, v -> c.maces = v,
                "Smash sound and dust play the moment you hit."));
        rows.addChild(toggle("Spears", c.spears, v -> c.spears = v,
                "Charges are no longer cut short by late server messages, and jab hits sound right away."));
        layout.addToContents(grid);

        layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(200).build());
        layout.visitWidgets(this::addRenderableWidget);
        this.repositionElements();
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
    }

    @Override
    public void onClose() {
        Config.save();
        Screens.open(parent);
    }

    private static Button toggle(String name, boolean value, Consumer<Boolean> set, String help) {
        boolean[] state = {value};
        Function<Boolean, Component> label = on -> Component.literal(name + ": ").append(on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
        return Button.builder(label.apply(value), button -> {
                    state[0] = !state[0];
                    set.accept(state[0]);
                    button.setMessage(label.apply(state[0]));
                })
                .width(160)
                .tooltip(Tooltip.create(Component.literal(help)))
                .build();
    }
}
