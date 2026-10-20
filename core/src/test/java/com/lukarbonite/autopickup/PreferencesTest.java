package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.core.CommandLogic;
import com.lukarbonite.autopickup.core.InMemoryPreferenceStore;
import com.lukarbonite.autopickup.core.Settings;
import com.lukarbonite.autopickup.core.Toggle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Players' own preferences (one store, set by command or synced by the client) and the /autopickup table. */
class PreferencesTest {

    private AutoPickupConfig cfg;
    private InMemoryPreferenceStore store;

    @BeforeEach
    void setUp() {
        store = new InMemoryPreferenceStore();
        PlayerConfigs.setPreferenceStore(store);
        cfg = AutoPickupConfig.getInstance();
        cfg.set(Toggle.MOB_XP, false);
        cfg.setAllowed(Toggle.MOB_XP, true);
    }

    private static int syncMask(boolean mobXp) {
        return mobXp ? CommandLogic.FLAG_MOB_XP : 0;
    }

    @Test
    void commandPreferenceIsStoredAndReadBackAfterRestart() {
        UUID player = UUID.randomUUID();
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", Boolean.TRUE);
        assertEquals(Boolean.TRUE, store.stored.get(player).get(Toggle.MOB_XP));

        // A restart: same store, empty cache.
        PlayerConfigs.setPreferenceStore(store);
        Settings.Resolved r = Settings.resolve(player, Toggle.MOB_XP);
        assertTrue(r.value);
        assertEquals(Settings.Source.YOUR_SETTING, r.source);
    }

    @Test
    void syncedPreferencesAreStoredToo() {
        // A mod player who later joins without the mod keeps what their client last sent.
        UUID player = UUID.randomUUID();
        CommandLogic.applyClientSync(player, syncMask(true));
        PlayerConfigs.setPreferenceStore(store);
        assertTrue(Settings.isMobXpEnabled(player));
    }

    @Test
    void syncReplacingAChangedValueAsksForTheNote() {
        UUID player = UUID.randomUUID();
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", Boolean.TRUE);
        assertTrue(CommandLogic.applyClientSync(player, syncMask(false)));
        assertFalse(Settings.isMobXpEnabled(player));
    }

    @Test
    void firstSyncAndRepeatedSyncsGiveNoNote() {
        UUID player = UUID.randomUUID();
        assertFalse(CommandLogic.applyClientSync(player, syncMask(true)), "nothing stored yet");
        assertFalse(CommandLogic.applyClientSync(player, syncMask(true)), "same values again");
    }

    @Test
    void writesOnlyWhenAValueChanges() {
        UUID player = UUID.randomUUID();
        CommandLogic.applyClientSync(player, syncMask(true));
        int saves = store.saves;
        CommandLogic.applyClientSync(player, syncMask(true));
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", Boolean.TRUE);
        assertEquals(saves, store.saves);
    }

    @Test
    void readsEachPlayerOnceIncludingNoFile() {
        UUID stranger = UUID.randomUUID();
        Settings.isMobXpEnabled(stranger);
        Settings.isMobXpEnabled(stranger);
        Settings.resolve(stranger, Toggle.MASTER);
        assertEquals(1, store.loads);
        assertEquals(0, store.saves);
    }

    @Test
    void resetRemovesTheValue() {
        UUID player = UUID.randomUUID();
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", Boolean.TRUE);
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", null);
        assertNull(store.stored.get(player), "an empty preference set removes the player's entry");
        assertEquals(Settings.Source.SERVER_DEFAULT, Settings.resolve(player, Toggle.MOB_XP).source);
    }

    @Test
    void overrideStillWins() {
        UUID player = UUID.randomUUID();
        CommandLogic.applyClientSync(player, syncMask(true));
        PlayerConfigs.setAdminOverride(player, "mobXp", Boolean.FALSE);
        Settings.Resolved r = Settings.resolve(player, Toggle.MOB_XP);
        assertFalse(r.value);
        assertEquals(Settings.Source.ADMIN_OVERRIDE, r.source);
        PlayerConfigs.setAdminOverride(player, "mobXp", null);
    }

    // --- FilePreferenceStore ---

    @Test
    void fileStoreKeepsOnlySetKeysAndReplacesAtomically() throws IOException {
        Path dir = Files.createTempDirectory("ap-prefs");
        FilePreferenceStore files = new FilePreferenceStore(dir);
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000004");
        assertTrue(files.load(player).isEmpty(), "no file means no preferences");

        Map<Toggle, Boolean> prefs = new EnumMap<>(Toggle.class);
        prefs.put(Toggle.MOB_XP, Boolean.TRUE);
        files.save(player, prefs);
        assertEquals("{\n  \"mobXp\": true\n}",
                new String(Files.readAllBytes(files.file(player)), StandardCharsets.UTF_8).replace("\r\n", "\n"));
        assertEquals(prefs, files.load(player));

        prefs.put(Toggle.BLOCKS, Boolean.FALSE);
        files.save(player, prefs);
        assertEquals(prefs, files.load(player));
        try (DirectoryStream<Path> s = Files.newDirectoryStream(dir, "*.tmp")) {
            assertFalse(s.iterator().hasNext(), "no temporary file left behind");
        }

        files.save(player, new EnumMap<Toggle, Boolean>(Toggle.class));
        assertFalse(Files.exists(files.file(player)), "clearing everything deletes the file");
    }

    @Test
    void fileStoreBacksUpABrokenFile() throws IOException {
        Path dir = Files.createTempDirectory("ap-prefs");
        FilePreferenceStore files = new FilePreferenceStore(dir);
        UUID player = UUID.randomUUID();
        Files.write(files.file(player), "{ nope".getBytes(StandardCharsets.UTF_8));
        assertTrue(files.load(player).isEmpty());
        assertFalse(Files.exists(files.file(player)));
    }

    @Test
    void singleplayerPreferencesLiveUnderTheWorld() {
        Path dir = ConfigFiles.worldDir("My World");
        assertEquals("My_World", dir.getFileName().toString());
        assertEquals("worlds", dir.getParent().getFileName().toString());
    }

    // --- /autopickup table ---

    @Test
    void consoleTableHasNoYouColumn() {
        List<CommandLogic.StatusRow> rows = CommandLogic.statusRows(null);
        assertEquals(Toggle.COUNT, rows.size());
        for (CommandLogic.StatusRow row : rows) assertNull(row.viewer);
        assertFalse(CommandLogic.statusHeader(false).contains("You"));
    }

    @Test
    void playerTableColumnsLineUp() {
        UUID player = UUID.randomUUID();
        cfg.setAllowed(Toggle.MOB_LOOT, false);
        int youColumn = CommandLogic.statusHeader(true).indexOf("You");
        for (CommandLogic.StatusRow row : CommandLogic.statusRows(player)) {
            assertNotNull(row.viewer);
            String line = row.label() + row.serverPrefix() + CommandLogic.onOff(row.value) + row.serverSuffix() + row.serverPadding();
            assertEquals(youColumn, line.length(), row.name);
            String you = CommandLogic.onOff(row.viewer.value) + row.viewerPadding();
            assertEquals(4, you.length(), row.name); // Source labels line up after "ON  " / "OFF "
        }
        cfg.setAllowed(Toggle.MOB_LOOT, true);
    }

    @Test
    void clientDecideShowsDefault() {
        CommandLogic.StatusRow mobXp = CommandLogic.statusRows(null).get(Toggle.MOB_XP.ordinal());
        assertEquals("CLIENT DECIDE (default: OFF)", mobXp.serverPrefix() + CommandLogic.onOff(mobXp.value) + mobXp.serverSuffix());
    }
}
