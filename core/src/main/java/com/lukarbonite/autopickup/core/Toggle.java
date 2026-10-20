package com.lukarbonite.autopickup.core;

/**
 * The per-player settings. Adding one means adding a constant here; config files, commands, sync
 * and the client screens all iterate over {@link #values()}.
 *
 * <p>The order is part of the wire format: {@link #bit()} is {@code 1 << ordinal()} in the
 * {@code ap_config_sync} mask, and {@code [AP_DATA]} / {@code [AP_GLOBAL]} pack two bits per toggle
 * at {@code ordinal() * 2}. Append new toggles at the end and never reorder, or old clients break.
 *
 * <p>The JSON keys are given one by one rather than built from a pattern, because master does not
 * follow it ({@code autoPickup} / {@code allowMaster} / {@code overrideMaster}) and the on-disk names
 * must not change.
 */
public enum Toggle {
    MASTER("master", "Master Toggle", "Master Toggle", "autoPickup", "allowMaster", "overrideMaster", Defaults.MASTER),
    BLOCKS("blocks", "Blocks", "Pickup Blocks", "autoPickupBlocks", "allowBlocks", "overrideBlocks", Defaults.BLOCKS),
    BLOCK_XP("blockXp", "Block XP", "Pickup Block XP", "autoPickupBlockXp", "allowBlockXp", "overrideBlockXp", Defaults.BLOCK_XP),
    MOB_LOOT("mobLoot", "Mob Loot", "Pickup Mob Loot", "autoPickupMobLoot", "allowMobLoot", "overrideMobLoot", Defaults.MOB_LOOT),
    MOB_XP("mobXp", "Mob XP", "Pickup Mob XP", "autoPickupMobXp", "allowMobXp", "overrideMobXp", Defaults.MOB_XP),
    SPLIT_MOB_LOOT("splitMobLoot", "Split Mob Loot", "Split Mob Loot", "autoPickupSplitMobLoot", "allowSplitMobLoot", "overrideSplitMobLoot", Defaults.SPLIT_MOB_LOOT),
    SPLIT_MOB_XP("splitMobXp", "Split Mob XP", "Split Mob XP", "autoPickupSplitMobXp", "allowSplitMobXp", "overrideSplitMobXp", Defaults.SPLIT_MOB_XP);

    /** How many toggles there are, for the client's per-toggle arrays. */
    public static final int COUNT = values().length;

    /** Command, sync and client-file key ({@code /autopickup global blockXp}, {@code blockXp = true}). */
    public final String key;
    /** Row label in the {@code /autopickup} status table. */
    public final String label;
    /** Name on the config screens. */
    public final String uiName;
    /** The server value's key in global_config.json. */
    public final String configKey;
    /** The allow flag's key in global_config.json. */
    public final String allowKey;
    /** The admin override's key in player_overrides.json. */
    public final String overrideKey;
    public final boolean defaultValue;

    Toggle(String key, String label, String uiName, String configKey, String allowKey, String overrideKey,
           boolean defaultValue) {
        this.key = key;
        this.label = label;
        this.uiName = uiName;
        this.configKey = configKey;
        this.allowKey = allowKey;
        this.overrideKey = overrideKey;
        this.defaultValue = defaultValue;
    }

    /** This toggle's flag in the {@code ap_config_sync} mask. */
    public int bit() {
        return 1 << ordinal();
    }

    /** The {@code /autopickup global} key for this toggle's allow flag. */
    public String globalAllowKey() {
        return "allow_" + key;
    }

    /** The toggle with this key, ignoring case, or null. Also accepts the older alias "autopickup" for master. */
    public static Toggle byKey(String key) {
        if (key.equalsIgnoreCase("autopickup")) return MASTER;
        for (Toggle t : values()) {
            if (t.key.equalsIgnoreCase(key)) return t;
        }
        return null;
    }
}
