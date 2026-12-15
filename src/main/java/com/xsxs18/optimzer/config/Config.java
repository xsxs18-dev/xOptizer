package com.xsxs18.optimzer.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.xsxs18.optimzer.XsOptimzer;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Settings, stored in config/xsoptimzer.json. Unknown or missing keys fall back to the defaults below.
 */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("xsoptimzer.json");

    private static Config current = new Config();

    public boolean enabled = true;
    public boolean singleplayer = false;

    public boolean crystals = true;
    public boolean anchors = true;
    public boolean food = true;
    public boolean foodKeepSlowdown = true;
    public boolean crossbows = true;
    public boolean bows = true;
    public boolean pearls = true;
    public boolean windCharges = true;
    public boolean maces = true;
    public boolean spears = true;

    public static Config get() {
        return current;
    }

    public static void load() {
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
            XsOptimzer.LOG.warn("Could not read {}, using defaults", FILE, e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(current, writer);
            }
        } catch (IOException e) {
            XsOptimzer.LOG.warn("Could not save {}", FILE, e);
        }
    }
}
