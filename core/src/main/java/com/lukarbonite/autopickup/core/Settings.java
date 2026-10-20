package com.lukarbonite.autopickup.core;

import com.lukarbonite.autopickup.AutoPickupConfig;
import com.lukarbonite.autopickup.PlayerConfigs;

import java.util.UUID;

/**
 * Resolves a player's effective settings from the admin override, their own preference and the
 * server's global config, in that order. Their preference (the last value they set, by command or
 * through the mod's client) only counts when the server allows it. Keyed by UUID so it has no
 * Minecraft dependency; each version's {@code AutoPickupApi} passes its player's UUID in.
 */
public final class Settings {

    private Settings() {}

    /** Which tier decided a player's setting, as the {@code /autopickup} table shows it. */
    public enum Source {
        ADMIN_OVERRIDE("admin override"),
        YOUR_SETTING("your setting"),
        SERVER_DEFAULT("server default");

        public final String label;

        Source(String label) { this.label = label; }
    }

    /** A player's effective value for one setting, and where it came from. */
    public static final class Resolved {
        public final boolean value;
        public final Source source;

        Resolved(boolean value, Source source) {
            this.value = value;
            this.source = source;
        }
    }

    public static Resolved resolve(UUID player, Toggle t) {
        AutoPickupConfig cfg = AutoPickupConfig.getInstance();
        PlayerConfigs.PlayerState state = PlayerConfigs.peekState(player);
        Boolean override = state == null ? null : state.override(t);
        if (override != null) return new Resolved(override, Source.ADMIN_OVERRIDE);
        if (cfg.isAllowed(t)) {
            Boolean own = PlayerConfigs.preference(player, t);
            if (own != null) return new Resolved(own, Source.YOUR_SETTING);
        }
        return new Resolved(cfg.get(t), Source.SERVER_DEFAULT);
    }

    public static boolean isEnabled(UUID player, Toggle t) {
        return resolve(player, t).value;
    }

    public static boolean isMasterEnabled(UUID player) { return isEnabled(player, Toggle.MASTER); }
    public static boolean isBlocksEnabled(UUID player) { return isEnabled(player, Toggle.BLOCKS); }
    public static boolean isBlockXpEnabled(UUID player) { return isEnabled(player, Toggle.BLOCK_XP); }
    public static boolean isMobLootEnabled(UUID player) { return isEnabled(player, Toggle.MOB_LOOT); }
    public static boolean isMobXpEnabled(UUID player) { return isEnabled(player, Toggle.MOB_XP); }
    public static boolean isSplitMobLootEnabled(UUID player) { return isEnabled(player, Toggle.SPLIT_MOB_LOOT); }
    public static boolean isSplitMobXpEnabled(UUID player) { return isEnabled(player, Toggle.SPLIT_MOB_XP); }
}
