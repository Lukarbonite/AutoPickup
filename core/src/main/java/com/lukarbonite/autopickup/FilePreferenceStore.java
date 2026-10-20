package com.lukarbonite.autopickup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.lukarbonite.autopickup.core.PreferenceStore;
import com.lukarbonite.autopickup.core.Toggle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * One file per player, {@code <dir>/<uuid>.json}, holding only the settings they set, by command key:
 * {@code {"mobXp": true}}. Written through a temporary file and a move, so a crash mid-write never
 * leaves a half-written file behind.
 */
public final class FilePreferenceStore implements PreferenceStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path dir;

    public FilePreferenceStore(Path dir) {
        this.dir = dir;
    }

    @Override
    public Map<Toggle, Boolean> load(UUID player) {
        Map<Toggle, Boolean> preferences = new EnumMap<>(Toggle.class);
        Path file = file(player);
        if (!Files.exists(file)) return preferences;
        try {
            JsonElement root = new JsonParser().parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            if (!root.isJsonObject()) throw new JsonParseException("Expected a JSON object");
            JsonObject json = root.getAsJsonObject();
            for (Toggle t : Toggle.values()) {
                Boolean value = AutoPickupConfig.readBoolean(json, t.key);
                if (value != null) preferences.put(t, value);
            }
        } catch (IOException | JsonParseException e) {
            Path backup = ConfigFiles.backUpBroken(file);
            AutoPickupCommon.LOGGER.warn("Could not read {}; using no preferences for this player. The bad file was kept as {}",
                    file, backup, e);
            preferences.clear();
        }
        return preferences;
    }

    @Override
    public void save(UUID player, Map<Toggle, Boolean> preferences) {
        Path file = file(player);
        try {
            if (preferences.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            JsonObject json = new JsonObject();
            for (Toggle t : Toggle.values()) {
                Boolean value = preferences.get(t);
                if (value != null) json.addProperty(t.key, value);
            }
            Files.createDirectories(dir);
            Path tmp = dir.resolve(player + ".json.tmp");
            Files.write(tmp, GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            AutoPickupCommon.LOGGER.error("Failed to save preferences for {}", player, e);
        }
    }

    Path file(UUID player) {
        return dir.resolve(player + ".json");
    }
}
