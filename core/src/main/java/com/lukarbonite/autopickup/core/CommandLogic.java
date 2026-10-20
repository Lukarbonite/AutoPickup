package com.lukarbonite.autopickup.core;

import com.lukarbonite.autopickup.AutoPickupConfig;
import com.lukarbonite.autopickup.PlayerConfigs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The behavior behind {@code /autopickup} and {@code /ap_config_sync}, without the command framework.
 * Brigadier (1.13+) and the 1.12.2 command API each wire their own {@code AutoPickupCommand} to it.
 */
public final class CommandLogic {

    private CommandLogic() {}

    // Bit flags for Boolean configs (Global & Client Sync). The wire values, kept as literals so a
    // reordered Toggle shows up as a failing test instead of silently changing them; each equals
    // Toggle.bit() for the matching toggle.
    public static final int FLAG_MASTER         = 1;       // Bit 0
    public static final int FLAG_BLOCKS         = 2;       // Bit 1
    public static final int FLAG_BLOCK_XP       = 4;       // Bit 2
    public static final int FLAG_MOB_LOOT       = 8;       // Bit 3
    public static final int FLAG_MOB_XP         = 16;      // Bit 4
    public static final int FLAG_SPLIT_LOOT     = 32;      // Bit 5
    public static final int FLAG_SPLIT_XP       = 64;      // Bit 6

    /** Every {@code /autopickup global} key: each toggle's value key followed by its allow key. */
    public static final List<String> GLOBAL_KEYS;

    /** The per-player setting names, without "all". */
    public static final List<String> PLAYER_KEYS;

    /** The keys {@code setPlayerConfig} suggests: every setting plus "all". */
    public static final List<String> PLAYER_KEY_SUGGESTIONS;

    static {
        List<String> global = new ArrayList<>();
        List<String> player = new ArrayList<>();
        for (Toggle t : Toggle.values()) {
            global.add(t.key);
            global.add(t.globalAllowKey());
            player.add(t.key);
        }
        GLOBAL_KEYS = Collections.unmodifiableList(global);
        PLAYER_KEYS = Collections.unmodifiableList(new ArrayList<>(player));
        player.add("all");
        PLAYER_KEY_SUGGESTIONS = Collections.unmodifiableList(player);
    }

    // Prefixes of the server's hidden chat replies, which the mod's client intercepts instead of
    // showing in chat. Part of the wire format, like the masks.
    public static final String REPLY_DATA = "[AP_DATA] ";
    public static final String REPLY_PERM = "[AP_PERM] ";
    public static final String REPLY_GLOBAL = "[AP_GLOBAL] ";
    public static final String REPLY_OPEN_GUI = "[AP_OPEN_GUI]";

    /** True for one of the server's hidden replies. */
    public static boolean isReply(String text) {
        return text.startsWith(REPLY_DATA) || text.startsWith(REPLY_PERM)
                || text.startsWith(REPLY_GLOBAL) || text.startsWith(REPLY_OPEN_GUI);
    }

    public static final List<String> OVERRIDE_VALUES = Collections.unmodifiableList(Arrays.asList("true", "false", "reset"));

    /** Told to a player whose client sync replaced a preference they had, such as one set by command. */
    public static final String SYNC_REPLACED_NOTE = "Your AutoPickup settings were updated from your client";

    /**
     * {@code ap_config_sync}: stores the preferences a client sent as a {@code FLAG_*} bit mask.
     *
     * @return true if it changed a value the player already had; the command then shows
     *         {@link #SYNC_REPLACED_NOTE}
     */
    public static boolean applyClientSync(UUID player, int mask) {
        Map<Toggle, Boolean> preferences = new EnumMap<>(Toggle.class);
        for (Toggle t : Toggle.values()) preferences.put(t, (mask & t.bit()) != 0);
        return PlayerConfigs.setClientPreferences(player, preferences);
    }

    public static boolean isClientAllowed(AutoPickupConfig config, String key) {
        Toggle t = Toggle.byKey(key);
        return t != null && config.isAllowed(t);
    }

    /** Where a {@code setPlayerConfig} edit of one setting goes. */
    public enum PlayerEdit {
        /** An op: the saved admin override, which beats every other tier. */
        OVERRIDE,
        /** A player editing themselves: their own preference, which still respects {@code allow_*}. */
        PREFERENCE,
        DENIED
    }

    public static PlayerEdit playerEdit(boolean isOp, boolean isSelf, AutoPickupConfig config, String key) {
        if (isOp) return PlayerEdit.OVERRIDE;
        // A non-op must not write an admin override for themselves: it would outlive the allow flag
        // that let them make the edit, since overrides win over allow_* and are saved.
        if (isSelf && isClientAllowed(config, key)) return PlayerEdit.PREFERENCE;
        return PlayerEdit.DENIED;
    }

    /**
     * Stores an allowed edit in the tier {@link #playerEdit} chose.
     *
     * @return false, changing nothing, if the key is not a per-player setting
     */
    public static boolean applyPlayerEdit(PlayerEdit edit, UUID target, String key, Boolean value) {
        switch (edit) {
            case OVERRIDE: return PlayerConfigs.setAdminOverride(target, key, value);
            case PREFERENCE: return PlayerConfigs.setClientPreference(target, key, value);
            default: throw new IllegalArgumentException("Edit was denied");
        }
    }

    /** True if {@code key} (any case) names a per-player setting. "all" is not one; expand it first. */
    public static boolean isPlayerKey(String key) {
        return Toggle.byKey(key) != null;
    }

    /** A player's overrides, two bits per setting (see {@link #encodeTristate}), for {@code [AP_DATA]}. */
    public static int playerOverrideMask(UUID player) {
        PlayerConfigs.PlayerState s = PlayerConfigs.peekState(player);
        if (s == null) return 0; // No overrides: every setting unset
        int mask = 0;
        for (Toggle t : Toggle.values()) mask |= encodeTristate(s.override(t)) << (t.ordinal() * 2);
        return mask;
    }

    /** The global config, a value bit and an allow bit per setting, for {@code [AP_GLOBAL]}. */
    public static int globalMask() {
        AutoPickupConfig config = AutoPickupConfig.getInstance();
        int mask = 0;
        // Pack bits in pairs to match the UI loop (i*2 = val, i*2+1 = allow)
        for (Toggle t : Toggle.values()) {
            mask |= (config.get(t) ? 1 : 0) << (t.ordinal() * 2);
            mask |= (config.isAllowed(t) ? 1 : 0) << (t.ordinal() * 2 + 1);
        }
        return mask;
    }

    private static int encodeTristate(Boolean b) {
        if (b == null) return 0; // Server treats both Unset and Reset as null
        return b ? 1 : 2;        // 1 = True, 2 = False
    }

    /**
     * Parses a {@code setPlayerConfig} value: true, false, or reset/unset (null, back to the server default).
     *
     * @throws IllegalArgumentException for anything else
     */
    public static Boolean parseOverride(String value) {
        switch (value.toLowerCase()) {
            case "true": return Boolean.TRUE;
            case "false": return Boolean.FALSE;
            case "reset":
            case "unset": return null;
            default: throw new IllegalArgumentException("Value must be true, false, or reset");
        }
    }

    /** Expands "all" into every setting; any other key is returned as-is. */
    public static List<String> expandPlayerKey(String key) {
        return key.equalsIgnoreCase("all") ? PLAYER_KEYS : Collections.singletonList(key);
    }

    /**
     * Sets one global config key (any case) and saves the config.
     *
     * @return false, without saving, if the key is not one of {@link #GLOBAL_KEYS}
     */
    public static boolean setGlobal(String key, boolean value) {
        AutoPickupConfig config = AutoPickupConfig.getInstance();

        if (key.toLowerCase().startsWith("allow_")) {
            Toggle t = Toggle.byKey(key.substring("allow_".length()));
            if (t == null || key.equalsIgnoreCase("allow_autopickup")) return false;
            config.setAllowed(t, value);
        } else {
            Toggle t = Toggle.byKey(key);
            if (t == null || key.equalsIgnoreCase("autopickup")) return false;
            config.set(t, value);
        }

        config.save();
        return true;
    }

    /**
     * One line of the {@code /autopickup} status table. The text pieces are here so both command
     * classes lay the table out the same; they only add colors.
     */
    public static final class StatusRow {
        public final String name;
        /** The server's value: what anyone without an override or an allowed preference gets. */
        public final boolean value;
        public final boolean clientDecides;
        /** The viewing player's value and where it came from; null when the console views the table. */
        public final Settings.Resolved viewer;

        StatusRow(String name, boolean value, boolean clientDecides, Settings.Resolved viewer) {
            this.name = name;
            this.value = value;
            this.clientDecides = clientDecides;
            this.viewer = viewer;
        }

        /** The name padded to the table's first column, including the separator. */
        public String label() { return pad(name, NAME_WIDTH) + " | "; }

        /** Text before the server value: {@code "CLIENT DECIDE (default: "} when players choose, else empty. */
        public String serverPrefix() { return clientDecides ? "CLIENT DECIDE (default: " : ""; }

        /** Text after the server value. */
        public String serverSuffix() { return clientDecides ? ")" : ""; }

        /** Pads the server cell to its column and adds the separator before the You column. */
        public String serverPadding() {
            String cell = serverPrefix() + onOff(value) + serverSuffix();
            return pad("", SERVER_WIDTH - cell.length()) + " | ";
        }

        /** Space after the viewer's ON/OFF, so the source labels line up. */
        public String viewerPadding() { return viewer.value ? "  " : " "; }

        /** The viewer's source in parentheses, e.g. {@code "(server default)"}. */
        public String viewerSource() { return "(" + viewer.source.label + ")"; }
    }

    private static final int NAME_WIDTH = 20;
    private static final int SERVER_WIDTH = "CLIENT DECIDE (default: OFF)".length();

    public static String onOff(boolean value) { return value ? "ON" : "OFF"; }

    private static String pad(String text, int width) {
        StringBuilder b = new StringBuilder(text);
        while (b.length() < width) b.append(' ');
        return b.toString();
    }

    public static final String STATUS_TITLE = "--- AutoPickup Global Configuration ---";

    /** The column headings; with a viewer the table has a You column. */
    public static String statusHeader(boolean withViewer) {
        return withViewer
                ? pad("Feature", NAME_WIDTH) + " | " + pad("Server", SERVER_WIDTH) + " | You"
                : pad("Feature", NAME_WIDTH) + " | Server";
    }

    public static String statusRule(boolean withViewer) {
        return pad("", withViewer ? NAME_WIDTH + SERVER_WIDTH + 26 : NAME_WIDTH + SERVER_WIDTH + 3).replace(' ', '-');
    }

    /** The table's rows; {@code viewer} is the player looking at it, or null for the console. */
    public static List<StatusRow> statusRows(UUID viewer) {
        AutoPickupConfig c = AutoPickupConfig.getInstance();
        List<StatusRow> rows = new ArrayList<>();
        for (Toggle t : Toggle.values()) {
            rows.add(new StatusRow(t.label, c.get(t), c.isAllowed(t), viewer == null ? null : Settings.resolve(viewer, t)));
        }
        return rows;
    }
}
