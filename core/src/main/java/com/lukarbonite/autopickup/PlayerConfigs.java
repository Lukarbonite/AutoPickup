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
import com.google.gson.reflect.TypeToken;
import com.lukarbonite.autopickup.core.PreferenceStore;
import com.lukarbonite.autopickup.core.Toggle;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player settings: admin overrides, kept together in player_overrides.json, and each player's own
 * preferences, kept one file per player through a {@link PreferenceStore}.
 */
public class PlayerConfigs {
    private static final Path DEFAULT_PATH = AutoPickupCommon.getConfigDir().resolve("player_overrides.json");
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(PlayerState.class, new StateAdapter())
            .setPrettyPrinting().create();
    private static final Type STATES_TYPE = new TypeToken<Map<UUID, PlayerState>>(){}.getType();
    private static Path currentPath = DEFAULT_PATH;

    public static class PlayerState {
        // Overrides: What the admin forced (Saved). Absent means not overridden.
        private final Map<Toggle, Boolean> overrides = new EnumMap<>(Toggle.class);

        /** The admin override, or null if there is none. */
        public Boolean override(Toggle t) { return overrides.get(t); }

        void setOverride(Toggle t, Boolean value) {
            if (value == null) overrides.remove(t); else overrides.put(t, value);
        }

        boolean hasOverrides() {
            return !overrides.isEmpty();
        }
    }

    private static final Map<UUID, PlayerState> STATES = new ConcurrentHashMap<>();

    // Players' own preferences, read from the store on first use and kept here, including an empty
    // map for "no file", so each player's file is read at most once per world. Written back only when
    // a value changes.
    private static PreferenceStore preferenceStore = new FilePreferenceStore(AutoPickupCommon.getConfigDir().resolve("preferences"));
    private static final Map<UUID, Map<Toggle, Boolean>> preferences = new ConcurrentHashMap<>();

    /** The player's override state, created if missing. For writes; lookups use {@link #peekState}. */
    public static PlayerState getState(UUID uuid) {
        return STATES.computeIfAbsent(uuid, k -> new PlayerState());
    }

    /** The player's override state, or null if nothing was ever set for them. Never adds an entry. */
    public static PlayerState peekState(UUID uuid) {
        return STATES.get(uuid);
    }

    /**
     * Called when a world/server starts. Saves any existing overrides, switches to the per-world
     * paths (singleplayer) or the shared ones (dedicated), then loads the overrides. Preferences
     * load per player on first use.
     */
    public static void loadForWorld(boolean dedicatedServer, String levelName) {
        // Save and clear before switching worlds
        if (!STATES.isEmpty()) save();
        STATES.clear();

        currentPath = dedicatedServer ? DEFAULT_PATH : ConfigFiles.worldFile("overrides", levelName);
        Path preferencesDir = dedicatedServer
                ? AutoPickupCommon.getConfigDir().resolve("preferences")
                : ConfigFiles.worldDir(levelName).resolve("preferences");
        setPreferenceStore(new FilePreferenceStore(preferencesDir));

        load();
    }

    /** Swaps the preference store and forgets cached preferences; tests use an in-memory one. */
    public static void setPreferenceStore(PreferenceStore store) {
        preferenceStore = store;
        preferences.clear();
    }

    private static Map<Toggle, Boolean> preferences(UUID uuid) {
        return preferences.computeIfAbsent(uuid, k -> new EnumMap<>(preferenceStore.load(k)));
    }

    /** The player's own preference (set by command or synced by the mod's client), or null if they have none. */
    public static Boolean preference(UUID uuid, Toggle t) {
        return preferences(uuid).get(t);
    }

    /**
     * Stores the preferences a client synced, replacing stored values; saves only if one changed.
     *
     * @return true if a value the player already had was changed (for example one they set by
     *         command), so they can be told their client's settings replaced it
     */
    public static boolean setClientPreferences(UUID uuid, Map<Toggle, Boolean> synced) {
        Map<Toggle, Boolean> prefs = preferences(uuid);
        boolean changed = false;
        boolean overwrote = false;
        for (Map.Entry<Toggle, Boolean> e : synced.entrySet()) {
            Boolean old = prefs.put(e.getKey(), e.getValue());
            if (!e.getValue().equals(old)) {
                changed = true;
                if (old != null) overwrote = true;
            }
        }
        if (changed) preferenceStore.save(uuid, prefs);
        return overwrote;
    }

    /**
     * Sets one preference by setting key, as a player editing their own settings by command does.
     * Null clears it, back to the server default. Saved only if it changed.
     *
     * @return false, changing nothing, if the key is not a per-player setting
     */
    public static boolean setClientPreference(UUID uuid, String key, Boolean value) {
        Toggle t = Toggle.byKey(key);
        if (t == null) return false;
        Map<Toggle, Boolean> prefs = preferences(uuid);
        Boolean old = value == null ? prefs.remove(t) : prefs.put(t, value);
        if (old == null ? value != null : !old.equals(value)) preferenceStore.save(uuid, prefs);
        return true;
    }

    /**
     * Sets or clears (null) one saved admin override by setting key, then saves.
     *
     * @return false, changing and saving nothing, if the key is not a per-player setting
     */
    public static boolean setAdminOverride(UUID uuid, String key, Boolean value) {
        Toggle t = Toggle.byKey(key);
        if (t == null) return false;
        getState(uuid).setOverride(t, value);
        save();
        return true;
    }

    public static void load() {
        if (!Files.exists(currentPath)) return;
        try (Reader reader = Files.newBufferedReader(currentPath)) {
            Map<UUID, PlayerState> loaded = GSON.fromJson(reader, STATES_TYPE);
            if (loaded != null) {
                // A "uuid": null entry would make the ConcurrentHashMap throw; it means no overrides.
                for (Map.Entry<UUID, PlayerState> e : loaded.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) STATES.put(e.getKey(), e.getValue());
                }
            }
        } catch (IOException | JsonParseException e) {
            // Back the file up: the next save would otherwise overwrite the overrides it holds.
            Path backup = ConfigFiles.backUpBroken(currentPath);
            AutoPickupCommon.LOGGER.warn("Could not read player overrides from {}; starting with none. The bad file was kept as {}",
                    currentPath, backup, e);
        }
    }

    /** Saves the overrides. Preferences are saved as they change. */
    public static void save() {
        try (Writer writer = Files.newBufferedWriter(currentPath)) {
            writer.write(toJson());
        } catch (IOException e) {
            AutoPickupCommon.LOGGER.error("Failed to save player overrides", e);
        }
    }

    /** The file contents for the current overrides. */
    static String toJson() {
        // Skip players without overrides rather than writing an empty {} for each.
        Map<UUID, PlayerState> withOverrides = new HashMap<>();
        for (Map.Entry<UUID, PlayerState> e : STATES.entrySet()) {
            if (e.getValue().hasOverrides()) withOverrides.put(e.getKey(), e.getValue());
        }
        return GSON.toJson(withOverrides, STATES_TYPE);
    }

    /** Parses file contents (a UUID to overrides map); null for an empty file. */
    static Map<UUID, PlayerState> fromJson(String json) {
        return GSON.fromJson(json, STATES_TYPE);
    }

    /**
     * Reads and writes the flat {@code overrideBlocks}-style keys the file has always had, in
     * {@link Toggle} order. Unset overrides are left out, as Gson left out null fields. Missing keys
     * stay unset and unknown keys are ignored.
     */
    private static final class StateAdapter implements JsonSerializer<PlayerState>, JsonDeserializer<PlayerState> {
        @Override
        public JsonElement serialize(PlayerState state, Type type, JsonSerializationContext ctx) {
            JsonObject json = new JsonObject();
            for (Toggle t : Toggle.values()) {
                Boolean value = state.override(t);
                if (value != null) json.addProperty(t.overrideKey, value);
            }
            return json;
        }

        @Override
        public PlayerState deserialize(JsonElement element, Type type, JsonDeserializationContext ctx) {
            if (!element.isJsonObject()) throw new JsonParseException("Expected a JSON object, got " + element);
            JsonObject json = element.getAsJsonObject();
            PlayerState state = new PlayerState();
            for (Toggle t : Toggle.values()) state.setOverride(t, AutoPickupConfig.readBoolean(json, t.overrideKey));
            return state;
        }
    }
}
