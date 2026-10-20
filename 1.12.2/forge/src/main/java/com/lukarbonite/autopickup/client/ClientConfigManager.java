package com.lukarbonite.autopickup.client;

import java.util.Map;
import java.util.EnumMap;
import com.lukarbonite.autopickup.core.Toggle;
import com.lukarbonite.autopickup.AutoPickupCommon;
import com.lukarbonite.autopickup.ConfigFiles;
import com.lukarbonite.autopickup.core.Defaults;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The player's own preferences, kept per server (or singleplayer world) as a small TOML-style file. */
public class ClientConfigManager {
    private static final Path PRESETS_DIR = AutoPickupCommon.getConfigDir().resolve("presets");
    private static final Path DEFAULT_CONFIG = AutoPickupCommon.getConfigDir().resolve("client_default.toml");

    private static final ClientProfile activeProfile = new ClientProfile();
    private static Path currentFilePath = DEFAULT_CONFIG;

    // What the server lets this player choose, from its [AP_GLOBAL] reply. Everything until then.
    private static final Map<Toggle, Boolean> allowed = new EnumMap<>(Toggle.class);
    static { resetAllowed(); }

    public static class ClientProfile {
        private final Map<Toggle, Boolean> values = new EnumMap<>(Toggle.class);

        public ClientProfile() {
            for (Toggle t : Toggle.values()) values.put(t, t.defaultValue);
        }

        public boolean get(Toggle t) { return values.get(t); }
        public void set(Toggle t, boolean value) { values.put(t, value); }
    }

    static {
        try { Files.createDirectories(PRESETS_DIR); } catch (IOException e) { AutoPickupCommon.LOGGER.error("Failed to create client presets dir", e); }
        load(DEFAULT_CONFIG);
    }

    /** Switches to the profile for the current server or singleplayer world, or back to the default. */
    public static void updateConnection() {
        Minecraft client = Minecraft.getMinecraft();
        String id;
        if (client.isIntegratedServerRunning() && client.getIntegratedServer() != null) {
            id = "sp_" + client.getIntegratedServer().getWorldName();
        } else if (client.getCurrentServerData() != null) {
            id = "mp_" + client.getCurrentServerData().serverIP.replace(":", "_");
        } else {
            useDefault();
            return;
        }
        id = ConfigFiles.sanitize(id);
        currentFilePath = PRESETS_DIR.resolve(id + ".toml");
        load(currentFilePath);
    }

    /** Back to client_default.toml, for when the player leaves a world. */
    public static void useDefault() {
        currentFilePath = DEFAULT_CONFIG;
        load(currentFilePath);
    }

    public static void load(Path path) {
        if (!Files.exists(path)) {
            if (!path.equals(DEFAULT_CONFIG) && Files.exists(DEFAULT_CONFIG)) {
                load(DEFAULT_CONFIG);
                save();
            } else {
                save();
            }
            return;
        }
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String line : lines) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split("=", 2);
                if (parts.length != 2) continue;
                String key = parts[0].trim();
                String val = parts[1].trim();
                Toggle t = Toggle.byKey(key);
                if (t != null) activeProfile.set(t, Boolean.parseBoolean(val));
            }
        } catch (IOException e) {
            AutoPickupCommon.LOGGER.error("Failed to load client config", e);
        }
    }

    public static void save() {
        List<String> lines = new ArrayList<>();
        lines.add("# AutoPickup Client Configuration");
        for (Toggle t : Toggle.values()) lines.add(t.key + " = " + activeProfile.get(t));
        try { Files.write(currentFilePath, lines, StandardCharsets.UTF_8); } catch (IOException e) { AutoPickupCommon.LOGGER.error("Failed to save client config", e); }
    }

    public static ClientProfile getProfile() { return activeProfile; }

    public static boolean isEnabled(Toggle t) { return activeProfile.get(t); }

    public static boolean isAllowed(Toggle t) { return allowed.get(t); }
    public static void setAllowed(Toggle t, boolean value) { allowed.put(t, value); }

    /** Back to allowing everything, as before any server has said otherwise. */
    public static void resetAllowed() {
        for (Toggle t : Toggle.values()) allowed.put(t, Defaults.ALLOW);
    }
}
