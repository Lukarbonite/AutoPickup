package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.core.CommandLogic;
import com.lukarbonite.autopickup.core.Defaults;
import com.lukarbonite.autopickup.core.Toggle;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks the on-disk and wire formats in place, so a change to {@link Toggle} or the Gson adapters
 * cannot silently break existing config files or clients on other versions.
 */
class ConfigFormatTest {

    // What plain Gson wrote for a default AutoPickupConfig before the Toggle enum.
    private static final String DEFAULT_GLOBAL_JSON = "{\n"
            + "  \"autoPickup\": true,\n"
            + "  \"autoPickupBlocks\": true,\n"
            + "  \"autoPickupBlockXp\": true,\n"
            + "  \"autoPickupMobLoot\": false,\n"
            + "  \"autoPickupMobXp\": false,\n"
            + "  \"autoPickupSplitMobLoot\": false,\n"
            + "  \"autoPickupSplitMobXp\": false,\n"
            + "  \"allowMaster\": true,\n"
            + "  \"allowBlocks\": true,\n"
            + "  \"allowBlockXp\": true,\n"
            + "  \"allowMobLoot\": true,\n"
            + "  \"allowMobXp\": true,\n"
            + "  \"allowSplitMobLoot\": true,\n"
            + "  \"allowSplitMobXp\": true\n"
            + "}";

    @Test
    void readmeSampleParses() throws IOException {
        String readme = new String(Files.readAllBytes(Paths.get("..", "README.md")), StandardCharsets.UTF_8);
        int section = readme.indexOf("global_config.json");
        int start = readme.indexOf("```json", section) + "```json".length();
        int end = readme.indexOf("```", start);
        AutoPickupConfig config = AutoPickupConfig.fromJson(readme.substring(start, end));

        assertNotNull(config);
        for (Toggle t : Toggle.values()) {
            assertEquals(t.defaultValue, config.get(t), t.configKey);
            assertEquals(Defaults.ALLOW, config.isAllowed(t), t.allowKey);
        }
    }

    @Test
    void defaultsWriteTheSameFileAsBefore() {
        assertEquals(DEFAULT_GLOBAL_JSON, new AutoPickupConfig().toJson().replace("\r\n", "\n"));
    }

    @Test
    void saveAndReloadGivesTheSameFile() {
        AutoPickupConfig config = new AutoPickupConfig();
        config.set(Toggle.MOB_LOOT, true);
        config.setAllowed(Toggle.SPLIT_MOB_XP, false);
        String json = config.toJson();

        AutoPickupConfig reloaded = AutoPickupConfig.fromJson(json);
        assertEquals(json, reloaded.toJson());
        assertTrue(reloaded.get(Toggle.MOB_LOOT));
        assertFalse(reloaded.isAllowed(Toggle.SPLIT_MOB_XP));
    }

    @Test
    void missingKeysGetDefaultsAndUnknownKeysAreIgnored() {
        AutoPickupConfig config = AutoPickupConfig.fromJson("{\"allowBlocks\": false, \"somethingElse\": 3}");
        assertFalse(config.isAllowed(Toggle.BLOCKS));
        for (Toggle t : Toggle.values()) assertEquals(t.defaultValue, config.get(t));
        assertTrue(config.isAllowed(Toggle.MASTER));
    }

    @Test
    void stringBooleansReadLikeGsonDid() {
        assertTrue(AutoPickupConfig.fromJson("{\"autoPickupMobXp\": \"true\"}").get(Toggle.MOB_XP));
    }

    @Test
    void unsetOverridesAreNotWritten() {
        PlayerConfigs.loadForWorld(false, "format test");
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000001");
        PlayerConfigs.setAdminOverride(player, "mobXp", Boolean.TRUE);

        String expected = "{\n"
                + "  \"00000000-0000-0000-0000-000000000001\": {\n"
                + "    \"overrideMobXp\": true\n"
                + "  }\n"
                + "}";
        assertEquals(expected, PlayerConfigs.toJson().replace("\r\n", "\n"));
    }

    @Test
    void overridesReadBack() {
        Map<UUID, PlayerConfigs.PlayerState> states = PlayerConfigs.fromJson(
                "{\"00000000-0000-0000-0000-000000000002\": {\"overrideMaster\": false, \"overrideBlocks\": null}}");
        PlayerConfigs.PlayerState state = states.get(UUID.fromString("00000000-0000-0000-0000-000000000002"));
        assertEquals(Boolean.FALSE, state.override(Toggle.MASTER));
        assertNull(state.override(Toggle.BLOCKS));
        assertNull(state.override(Toggle.MOB_XP));
    }

    @Test
    void bitsMatchTheWireFlags() {
        assertEquals(CommandLogic.FLAG_MASTER, Toggle.MASTER.bit());
        assertEquals(CommandLogic.FLAG_BLOCKS, Toggle.BLOCKS.bit());
        assertEquals(CommandLogic.FLAG_BLOCK_XP, Toggle.BLOCK_XP.bit());
        assertEquals(CommandLogic.FLAG_MOB_LOOT, Toggle.MOB_LOOT.bit());
        assertEquals(CommandLogic.FLAG_MOB_XP, Toggle.MOB_XP.bit());
        assertEquals(CommandLogic.FLAG_SPLIT_LOOT, Toggle.SPLIT_MOB_LOOT.bit());
        assertEquals(CommandLogic.FLAG_SPLIT_XP, Toggle.SPLIT_MOB_XP.bit());
        assertEquals(1, CommandLogic.FLAG_MASTER);
        assertEquals(64, CommandLogic.FLAG_SPLIT_XP);
    }

    @Test
    void globalMaskKeepsValueAllowPairs() {
        AutoPickupConfig cfg = AutoPickupConfig.getInstance();
        boolean oldValue = cfg.get(Toggle.MOB_LOOT);
        boolean oldAllow = cfg.isAllowed(Toggle.SPLIT_MOB_XP);
        cfg.set(Toggle.MOB_LOOT, true);
        cfg.setAllowed(Toggle.SPLIT_MOB_XP, false);

        int mask = CommandLogic.globalMask();
        assertTrue((mask & (1 << 6)) != 0);   // mobLoot value at i*2 = 6
        assertFalse((mask & (1 << 13)) != 0); // splitMobXp allow at i*2+1 = 13

        cfg.set(Toggle.MOB_LOOT, oldValue);
        cfg.setAllowed(Toggle.SPLIT_MOB_XP, oldAllow);
    }

    @Test
    void commandKeysAreUnchanged() {
        assertEquals(java.util.Arrays.asList("master", "allow_master", "blocks", "allow_blocks", "blockXp", "allow_blockXp",
                "mobLoot", "allow_mobLoot", "mobXp", "allow_mobXp", "splitMobLoot", "allow_splitMobLoot",
                "splitMobXp", "allow_splitMobXp"), CommandLogic.GLOBAL_KEYS);
    }
}
