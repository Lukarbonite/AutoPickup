package com.lukarbonite.autopickup.core;

import com.lukarbonite.autopickup.AutoPickupConfig;
import com.lukarbonite.autopickup.PlayerConfigs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsTest {

    private AutoPickupConfig cfg;
    private UUID player;

    @BeforeEach
    void setUp() {
        PlayerConfigs.setPreferenceStore(new InMemoryPreferenceStore());
        cfg = AutoPickupConfig.getInstance();
        cfg.set(Toggle.MOB_XP, false);
        cfg.setAllowed(Toggle.MOB_XP, true);
        player = UUID.randomUUID();
    }

    @Test
    void serverConfigStartsFromDefaults() {
        AutoPickupConfig fresh = new AutoPickupConfig();
        assertEquals(Defaults.MASTER, fresh.get(Toggle.MASTER));
        assertEquals(Defaults.MOB_XP, fresh.get(Toggle.MOB_XP));
        assertEquals(Defaults.ALLOW, fresh.isAllowed(Toggle.MOB_XP));
    }

    @Test
    void neverSyncedPlayerGetsServerDefault() {
        // A vanilla client never sends ap_config_sync; it used to resolve mob XP to true here.
        assertFalse(Settings.isMobXpEnabled(player));
        cfg.set(Toggle.MOB_XP, true);
        assertTrue(Settings.isMobXpEnabled(player));
    }

    @Test
    void syncedPreferenceWinsWhenAllowed() {
        CommandLogic.applyClientSync(player, CommandLogic.FLAG_MOB_XP);
        assertTrue(Settings.isMobXpEnabled(player));
    }

    @Test
    void serverDefaultWinsWhenNotAllowed() {
        cfg.setAllowed(Toggle.MOB_XP, false);
        CommandLogic.applyClientSync(player, CommandLogic.FLAG_MOB_XP);
        assertFalse(Settings.isMobXpEnabled(player));

        cfg.set(Toggle.MOB_XP, true);
        CommandLogic.applyClientSync(player, 0);
        assertTrue(Settings.isMobXpEnabled(player));
    }

    @Test
    void overrideBeatsEverything() {
        CommandLogic.applyClientSync(player, CommandLogic.FLAG_MOB_XP);
        PlayerConfigs.setAdminOverride(player, "mobXp", Boolean.FALSE);
        assertFalse(Settings.isMobXpEnabled(player));
        PlayerConfigs.setAdminOverride(player, "mobXp", null);
        assertTrue(Settings.isMobXpEnabled(player));
    }

    @Test
    void editRouting() {
        assertEquals(CommandLogic.PlayerEdit.OVERRIDE, CommandLogic.playerEdit(true, false, cfg, "mobXp"));
        assertEquals(CommandLogic.PlayerEdit.PREFERENCE, CommandLogic.playerEdit(false, true, cfg, "mobXp"));
        assertEquals(CommandLogic.PlayerEdit.DENIED, CommandLogic.playerEdit(false, false, cfg, "mobXp"));
        cfg.setAllowed(Toggle.MOB_XP, false);
        assertEquals(CommandLogic.PlayerEdit.DENIED, CommandLogic.playerEdit(false, true, cfg, "mobXp"));
    }

    @Test
    void selfEditDoesNotOutliveAllowFlag() {
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", Boolean.TRUE);
        assertNull(PlayerConfigs.getState(player).override(Toggle.MOB_XP));
        assertTrue(Settings.isMobXpEnabled(player));

        // The admin turns player choice off: the server default must apply again.
        cfg.setAllowed(Toggle.MOB_XP, false);
        assertFalse(Settings.isMobXpEnabled(player));
    }

    @Test
    void selfResetFallsBackToServerDefault() {
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", Boolean.TRUE);
        CommandLogic.applyPlayerEdit(CommandLogic.PlayerEdit.PREFERENCE, player, "mobXp", null);
        assertFalse(Settings.isMobXpEnabled(player));
    }
}
