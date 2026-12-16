package com.xsxs18.xoptizer.config;

import com.xsxs18.xoptizer.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.function.Consumer;

/** On/off switches in groups, scrolling when the window is small. Changes are saved when you leave the screen. */
public final class ConfigScreen extends Screen {
    private static final int BUTTON_WIDTH = 150;

    private final Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 26, 28);
    private ScrollableLayout scroll;

    public ConfigScreen(Screen parent) {
        super(Component.translatable("xoptizer.settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config c = Config.get();
        layout.addTitleHeader(this.title, this.font);

        GridLayout grid = new GridLayout().columnSpacing(6).rowSpacing(2);
        GridLayout.RowHelper rows = grid.createRowHelper(2);
        rows.addChild(toggle("enabled", c.enabled, v -> c.enabled = v));
        rows.addChild(toggle("singleplayer", c.singleplayer, v -> c.singleplayer = v));
        section(rows, "crystal");
        rows.addChild(toggle("crystals", c.crystals, v -> c.crystals = v));
        rows.addChild(toggle("anchors", c.anchors, v -> c.anchors = v));
        rows.addChild(toggle("totems", c.totems, v -> c.totems = v));
        rows.addChild(toggle("totemAntiGhost", c.totemAntiGhost, v -> c.totemAntiGhost = v));
        section(rows, "items");
        rows.addChild(toggle("food", c.food, v -> c.food = v));
        rows.addChild(toggle("foodKeepSlowdown", c.foodKeepSlowdown, v -> c.foodKeepSlowdown = v));
        rows.addChild(toggle("bows", c.bows, v -> c.bows = v));
        rows.addChild(toggle("crossbows", c.crossbows, v -> c.crossbows = v));
        rows.addChild(toggle("maces", c.maces, v -> c.maces = v));
        rows.addChild(toggle("spears", c.spears, v -> c.spears = v));
        section(rows, "throwables");
        rows.addChild(toggle("pearls", c.pearls, v -> c.pearls = v));
        rows.addChild(toggle("windCharges", c.windCharges, v -> c.windCharges = v));
        rows.addChild(toggle("xpBottles", c.xpBottles, v -> c.xpBottles = v));
        rows.addChild(toggle("potions", c.potions, v -> c.potions = v));
        rows.addChild(toggle("arrows", c.arrows, v -> c.arrows = v));
        rows.addChild(toggle("throwables", c.throwables, v -> c.throwables = v));
        scroll = new ScrollableLayout(this.minecraft, grid, 120);
        scroll.setMinWidth(BUTTON_WIDTH * 2 + 6);
        layout.addToContents(scroll);

        layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).width(200).build());
        layout.visitWidgets(this::addRenderableWidget);
        this.repositionElements();
    }

    @Override
    protected void repositionElements() {
        // As tall as the room between title and Done allows; it scrolls when the window is small.
        scroll.setMaxHeight(Math.max(40, this.height - layout.getHeaderHeight() - layout.getFooterHeight() - 8));
        layout.arrangeElements();
    }

    @Override
    public void onClose() {
        Config.save();
        Screens.open(parent);
    }

    private void section(GridLayout.RowHelper rows, String name) {
        StringWidget header = new StringWidget(BUTTON_WIDTH * 2 + 6, 11,
                Component.translatable("xoptizer.settings.section." + name).withStyle(s -> s.withColor(0xC8A8F0)), this.font);
        rows.addChild(header, 2);
    }

    private static Button toggle(String key, boolean value, Consumer<Boolean> set) {
        boolean[] state = {value};
        return Button.builder(label(key, value), button -> {
                    state[0] = !state[0];
                    set.accept(state[0]);
                    button.setMessage(label(key, state[0]));
                })
                .width(BUTTON_WIDTH)
                .tooltip(Tooltip.create(Component.translatable("xoptizer.option." + key + ".help")))
                .build();
    }

    private static MutableComponent label(String key, boolean on) {
        return Component.translatable("xoptizer.option." + key).append(": ").append(on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }
}
