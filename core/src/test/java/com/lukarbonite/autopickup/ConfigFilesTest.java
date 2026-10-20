package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.core.CommandLogic;
import com.lukarbonite.autopickup.core.Defaults;
import com.lukarbonite.autopickup.core.Settings;
import com.lukarbonite.autopickup.core.Toggle;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Config loading, saving and the command paths that write config. Uses the TestPlatformHelper folder. */
class ConfigFilesTest {

    @Test
    void sanitizeReplacesUnsafeCharacters() {
        assertEquals("My_World_1_", ConfigFiles.sanitize("My World/1:"));
        assertEquals("ok-name.v2", ConfigFiles.sanitize("ok-name.v2"));
    }

    @Test
    void worldFileCreatesWorldsFolder() throws IOException {
        Path file = ConfigFiles.worldFile("global", "Fresh World");
        assertTrue(Files.isDirectory(file.getParent()));
        assertEquals("global_Fresh_World.json", file.getFileName().toString());
    }

    @Test
    void malformedGlobalConfigIsBackedUpAndReplacedByDefaults() throws IOException {
        Path file = ConfigFiles.worldFile("global", "broken");
        deleteBackups(file);
        Files.write(file, "{ \"autoPickupMobXp\": tru".getBytes(StandardCharsets.UTF_8));

        AutoPickupConfig.loadForWorld(false, "broken");

        assertEquals(Defaults.MOB_XP, AutoPickupConfig.getInstance().get(Toggle.MOB_XP));
        assertTrue(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains("autoPickupMobXp"));
        assertEquals(1, countBackups(file));
    }

    @Test
    void malformedOverridesAreBackedUp() throws IOException {
        Path file = ConfigFiles.worldFile("overrides", "broken");
        deleteBackups(file);
        Files.write(file, "not json".getBytes(StandardCharsets.UTF_8));

        PlayerConfigs.loadForWorld(false, "broken");

        assertFalse(Files.exists(file));
        assertEquals(1, countBackups(file));
    }

    @Test
    void saveSkipsPlayersWithoutOverrides() throws IOException {
        PlayerConfigs.loadForWorld(false, "lean save");
        UUID synced = UUID.randomUUID();
        UUID overridden = UUID.randomUUID();
        CommandLogic.applyClientSync(synced, CommandLogic.FLAG_MASTER);
        PlayerConfigs.setAdminOverride(overridden, "mobXp", Boolean.TRUE);

        String json = new String(Files.readAllBytes(ConfigFiles.worldFile("overrides", "lean save")), StandardCharsets.UTF_8);
        assertTrue(json.contains(overridden.toString()));
        assertFalse(json.contains(synced.toString()));
    }

    @Test
    void lookupsDoNotCreateEntries() {
        UUID stranger = UUID.randomUUID();
        Settings.isMobXpEnabled(stranger);
        CommandLogic.playerOverrideMask(stranger);
        assertNull(PlayerConfigs.peekState(stranger));
    }

    @Test
    void unknownKeysChangeNothing() {
        UUID player = UUID.randomUUID();
        assertFalse(PlayerConfigs.setAdminOverride(player, "nonsense", Boolean.TRUE));
        assertFalse(PlayerConfigs.setClientPreference(player, "nonsense", Boolean.TRUE));
        assertFalse(CommandLogic.setGlobal("nonsense", true));
        assertFalse(CommandLogic.isPlayerKey("nonsense"));
        assertTrue(CommandLogic.isPlayerKey("MOBXP"));
    }

    @Test
    void globalKeysAreCaseInsensitive() {
        AutoPickupConfig cfg = AutoPickupConfig.getInstance();
        cfg.set(Toggle.BLOCK_XP, true);
        assertTrue(CommandLogic.setGlobal("blockxp", false));
        assertFalse(cfg.get(Toggle.BLOCK_XP));
        assertTrue(CommandLogic.setGlobal("ALLOW_BLOCKXP", false));
        assertFalse(cfg.isAllowed(Toggle.BLOCK_XP));
        cfg.set(Toggle.BLOCK_XP, true);
        cfg.setAllowed(Toggle.BLOCK_XP, true);
    }

    private static int countBackups(Path file) throws IOException {
        int n = 0;
        try (DirectoryStream<Path> s = Files.newDirectoryStream(file.getParent(), file.getFileName() + ".broken-*")) {
            for (Path ignored : s) n++;
        }
        return n;
    }

    private static void deleteBackups(Path file) throws IOException {
        try (DirectoryStream<Path> s = Files.newDirectoryStream(file.getParent(), file.getFileName() + ".broken-*")) {
            for (Path p : s) Files.delete(p);
        }
    }
}
