package com.lukarbonite.autopickup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.lukarbonite.autopickup.core.Defaults;
import com.lukarbonite.autopickup.core.Toggle;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

public class AutoPickupConfig {
    private static final Path DEFAULT_PATH = AutoPickupCommon.getConfigDir().resolve("global_config.json");
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(AutoPickupConfig.class, new Adapter())
            .setPrettyPrinting().create();
    private static AutoPickupConfig INSTANCE;
    private static Path currentPath = DEFAULT_PATH;

    // --- Core States ---
    private final Map<Toggle, Boolean> values = new EnumMap<>(Toggle.class);

    // --- Allowance States (Per-setting) ---
    private final Map<Toggle, Boolean> allows = new EnumMap<>(Toggle.class);

    public AutoPickupConfig() {
        for (Toggle t : Toggle.values()) {
            values.put(t, t.defaultValue);
            allows.put(t, Defaults.ALLOW);
        }
    }

    /** The server's value for a toggle, used when the player has no override and no allowed preference. */
    public boolean get(Toggle t) { return values.get(t); }
    public void set(Toggle t, boolean value) { values.put(t, value); }

    /** Whether players may choose this toggle themselves. */
    public boolean isAllowed(Toggle t) { return allows.get(t); }
    public void setAllowed(Toggle t, boolean allowed) { allows.put(t, allowed); }

    /** The current config; defaults until {@link #reload()} or {@link #loadForWorld} has run. */
    public static AutoPickupConfig getInstance() {
        if (INSTANCE == null) INSTANCE = new AutoPickupConfig();
        return INSTANCE;
    }

    /**
     * Called when a world/server starts. Saves any existing config, switches to
     * the per-world path (singleplayer) or the shared path (dedicated), then loads.
     */
    public static void loadForWorld(boolean dedicatedServer, String levelName) {
        // Save whatever was loaded before switching paths
        if (INSTANCE != null) INSTANCE.save();

        currentPath = dedicatedServer ? DEFAULT_PATH : ConfigFiles.worldFile("global", levelName);
        reload();
    }

    /** Replaces the current config with the file at the current path. The one place INSTANCE is loaded. */
    public static void reload() {
        INSTANCE = read();
    }

    /**
     * Reads the file at the current path. A missing or empty file gives defaults, saved so there is
     * a file to edit. A file that cannot be read or parsed is backed up first and then replaced by
     * defaults, so a typo in the JSON never stops the server from starting.
     */
    private static AutoPickupConfig read() {
        if (Files.exists(currentPath)) {
            try {
                String json = new String(Files.readAllBytes(currentPath), StandardCharsets.UTF_8);
                AutoPickupConfig loaded = fromJson(json);
                if (loaded != null) return loaded;
            } catch (IOException | JsonParseException e) {
                Path backup = ConfigFiles.backUpBroken(currentPath);
                if (backup == null) {
                    // Keep the broken file rather than overwrite it with defaults.
                    AutoPickupCommon.LOGGER.error("Could not read {}; using defaults for this session", currentPath, e);
                    return new AutoPickupConfig();
                }
                AutoPickupCommon.LOGGER.warn("Could not read {}; using defaults. The bad file was kept as {}", currentPath, backup, e);
            }
        }
        AutoPickupConfig defaults = new AutoPickupConfig();
        defaults.save();
        return defaults;
    }

    public void save() {
        try {
            Files.write(currentPath, toJson().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            AutoPickupCommon.LOGGER.error("Failed to save global config", e);
        }
    }

    /** The file contents for this config. */
    public String toJson() {
        return GSON.toJson(this);
    }

    /** Parses file contents; null for an empty file. */
    public static AutoPickupConfig fromJson(String json) {
        return GSON.fromJson(json, AutoPickupConfig.class);
    }

    /**
     * Reads and writes the flat keys the file has always had ({@code autoPickupBlocks},
     * {@code allowBlocks}, ...): every value first, then every allow flag, in {@link Toggle} order.
     * A missing (or null) key keeps its default and unknown keys are ignored, as with plain Gson fields.
     */
    private static final class Adapter implements JsonSerializer<AutoPickupConfig>, JsonDeserializer<AutoPickupConfig> {
        @Override
        public JsonElement serialize(AutoPickupConfig config, Type type, JsonSerializationContext ctx) {
            JsonObject json = new JsonObject();
            for (Toggle t : Toggle.values()) json.addProperty(t.configKey, config.get(t));
            for (Toggle t : Toggle.values()) json.addProperty(t.allowKey, config.isAllowed(t));
            return json;
        }

        @Override
        public AutoPickupConfig deserialize(JsonElement element, Type type, JsonDeserializationContext ctx) {
            if (!element.isJsonObject()) throw new JsonParseException("Expected a JSON object, got " + element);
            JsonObject json = element.getAsJsonObject();
            AutoPickupConfig config = new AutoPickupConfig();
            for (Toggle t : Toggle.values()) {
                Boolean value = readBoolean(json, t.configKey);
                if (value != null) config.set(t, value);
                Boolean allowed = readBoolean(json, t.allowKey);
                if (allowed != null) config.setAllowed(t, allowed);
            }
            return config;
        }
    }

    /**
     * The boolean at {@code key}, or null if it is missing or JSON null. Read the way Gson reads its
     * own boolean fields: a string is parsed ("true" is true, anything else false) and any other
     * non-boolean is an error.
     */
    static Boolean readBoolean(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (e == null || e.isJsonNull()) return null;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean();
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) return Boolean.parseBoolean(e.getAsString());
        throw new JsonParseException("Expected true or false for \"" + key + "\", got " + e);
    }
}
