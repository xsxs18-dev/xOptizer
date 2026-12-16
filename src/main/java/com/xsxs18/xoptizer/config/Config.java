package com.xsxs18.xoptizer.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.xsxs18.xoptizer.XOptizer;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Settings, stored in config/xoptizer.json. Unknown or missing keys fall back to the defaults below.
 */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("xoptizer.json");

    private static Config current = new Config();

    public boolean enabled = true;
    public boolean singleplayer = false;

    public boolean crystals = true;
    public boolean anchors = true;
    public boolean totems = true;
    public boolean totemAntiGhost = true;
    public boolean food = true;
    public boolean foodKeepSlowdown = true;
    public boolean crossbows = true;
    public boolean bows = true;
    public boolean pearls = true;
    public boolean windCharges = true;
    public boolean xpBottles = true;
    public boolean potions = true;
    public boolean arrows = true;
    public boolean throwables = true;
    public boolean maces = true;
    public boolean spears = true;

    public static Config get() {
        return current;
    }

    public static void load() {
        // Settings from before the rename to xOptizer are taken over once.
        Path old = FILE.resolveSibling("xsoptimzer.json");
        if (!Files.exists(FILE) && Files.exists(old)) {
            try {
                Files.move(old, FILE);
            } catch (IOException e) {
                XOptizer.LOG.warn("Could not take over {}", old, e);
            }
        }
        if (!Files.exists(FILE)) {
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(FILE)) {
            Config read = GSON.fromJson(reader, Config.class);
            if (read != null) {
                current = read;
            }
        } catch (IOException | RuntimeException e) {
            XOptizer.LOG.warn("Could not read {}, using defaults", FILE, e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(current, writer);
            }
        } catch (IOException e) {
            XOptizer.LOG.warn("Could not save {}", FILE, e);
        }
    }
}
