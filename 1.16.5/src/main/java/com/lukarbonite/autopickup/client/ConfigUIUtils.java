package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.core.Toggle;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.ChatFormatting;

public class ConfigUIUtils {

    // Per-toggle labels and command keys, indexed by Toggle.ordinal() like the sync arrays.
    public static final String[] NAMES = new String[Toggle.COUNT];
    public static final String[] KEYS = new String[Toggle.COUNT];

    static {
        for (Toggle t : Toggle.values()) {
            NAMES[t.ordinal()] = t.uiName;
            KEYS[t.ordinal()] = t.key;
        }
    }

    // --- State Snapshots ---
    public static final boolean[] sValsSnap = new boolean[Toggle.COUNT];
    public static final boolean[] sAllowsSnap = new boolean[Toggle.COUNT];
    public static final Tristate[] pValsSnap = new Tristate[Toggle.COUNT];

    public static void updateSnapshots() {
        for (int i = 0; i < Toggle.COUNT; i++) {
            sValsSnap[i] = ClientSyncHandler.sVals[i];
            sAllowsSnap[i] = ClientSyncHandler.sAllows[i];
            pValsSnap[i] = Tristate.fromEncoded(ClientSyncHandler.pValsEncoded[i]);
        }
    }

    public static void requestGlobalConfig() {
        if (Minecraft.getInstance().player != null && ClientNetworkManager.serverHasMod()) {
            ClientNetworkManager.sendCommand("autopickup query_global");
        }
    }

    // --- Shared Network/Admin Logic ---
    public static void applyAdminChanges() {
        if (!ClientSyncHandler.serverDataReceived) return;
        for (int i = 0; i < Toggle.COUNT; i++) {
            if (ClientSyncHandler.sVals[i] != sValsSnap[i]) {
                sendGlobal(KEYS[i], ClientSyncHandler.sVals[i]);
            }
            if (ClientSyncHandler.sAllows[i] != sAllowsSnap[i]) {
                sendGlobal("allow_" + KEYS[i], ClientSyncHandler.sAllows[i]);
            }

            Tristate currentP = Tristate.fromEncoded(ClientSyncHandler.pValsEncoded[i]);
            if (ClientSyncHandler.targetPlayerName != null && !ClientSyncHandler.targetPlayerName.isEmpty() && currentP != pValsSnap[i]) {
                sendPlayer(ClientSyncHandler.targetPlayerName, KEYS[i], currentP);
            }
        }
        updateSnapshots();
    }

    public static void sendGlobal(String key, boolean val) {
        if (Minecraft.getInstance().player != null) {
            ClientNetworkManager.sendCommand("autopickup global " + key + " " + val + " silent");
        }
    }

    public static void sendPlayer(String target, String key, Tristate val) {
        if (target.isEmpty() || Minecraft.getInstance().player == null) return;
        ClientNetworkManager.sendCommand("autopickup setPlayerConfig " + target + " " + key + " " + val.val + " silent");
    }

    // --- Enums ---
    public enum Tristate {
        UNSET("unset", ChatFormatting.GRAY),
        RESET("reset", ChatFormatting.YELLOW),
        TRUE("true", ChatFormatting.GREEN),
        FALSE("false", ChatFormatting.RED);

        public final String val;
        public final ChatFormatting fmt;

        Tristate(String v, ChatFormatting f) { this.val = v; this.fmt = f; }
        public Component getText() { return new TextComponent(name()).withStyle(fmt); }

        public static Tristate fromEncoded(int i) {
            switch (i) {
                case 1: return TRUE;
                case 2: return FALSE;
                case 3: return RESET;
                default: return UNSET;
            }
        }
    }

    public enum ServerControl {
        ON("ON", ChatFormatting.GREEN),
        OFF("OFF", ChatFormatting.RED),
        CLIENT("CLIENT DECIDE", ChatFormatting.AQUA);

        public final String label;
        public final ChatFormatting fmt;

        ServerControl(String l, ChatFormatting f) { this.label = l; this.fmt = f; }
        public Component getText() { return new TextComponent(label).withStyle(fmt); }

        public static ServerControl fromState(boolean val, boolean allow) {
            if (allow) return CLIENT;
            return val ? ON : OFF;
        }
    }
}