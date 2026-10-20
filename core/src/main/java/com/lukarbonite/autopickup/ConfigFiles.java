package com.lukarbonite.autopickup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** File naming and recovery shared by the server configs and the client presets. */
public final class ConfigFiles {

    private ConfigFiles() {}

    /** Makes a world or server name safe to use in a file name. */
    public static String sanitize(String name) {
        return name.replaceAll("[^a-zA-Z0-9_\\-.]", "_");
    }

    /**
     * The per-world file {@code worlds/<prefix>_<levelName>.json} in the config dir. Creates
     * {@code worlds/} itself, so callers do not depend on which config happened to load first.
     */
    public static Path worldFile(String prefix, String levelName) {
        Path dir = AutoPickupCommon.getConfigDir().resolve("worlds");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            AutoPickupCommon.LOGGER.error("Failed to create worlds config dir", e);
        }
        return dir.resolve(prefix + "_" + sanitize(levelName) + ".json");
    }

    /** The per-world folder {@code worlds/<levelName>/} in the config dir, for data kept in many files. */
    public static Path worldDir(String levelName) {
        return AutoPickupCommon.getConfigDir().resolve("worlds").resolve(sanitize(levelName));
    }

    /**
     * Moves a file that could not be read out of the way, so defaults can be saved in its place
     * without losing what the admin wrote.
     *
     * @return where it was moved, or null if the move failed
     */
    public static Path backUpBroken(Path file) {
        Path backup = file.resolveSibling(file.getFileName() + ".broken-" + System.currentTimeMillis());
        try {
            Files.move(file, backup);
            return backup;
        } catch (IOException e) {
            AutoPickupCommon.LOGGER.error("Failed to back up {}", file, e);
            return null;
        }
    }
}
