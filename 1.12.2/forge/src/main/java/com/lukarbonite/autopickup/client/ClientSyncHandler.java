package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.core.CommandLogic;
import com.lukarbonite.autopickup.core.Toggle;
import com.lukarbonite.autopickup.AutoPickupCommon;
import com.lukarbonite.autopickup.core.Defaults;
import net.minecraft.client.Minecraft;

/** Holds what the server last told this client, from its hidden {@code [AP_*]} chat replies. */
public class ClientSyncHandler {
    public static boolean isAdmin = false;
    public static boolean serverDataReceived = false;

    // The current state of server & player configs
    public static final boolean[] sVals = new boolean[Toggle.COUNT];
    public static final boolean[] sAllows = new boolean[Toggle.COUNT];
    public static final int[] pValsEncoded = new int[Toggle.COUNT]; // Store as ints to avoid Tristate enum dependency

    public static String targetPlayerName = "";

    static {
        reset();
    }

    /** Forgets everything the last server said, so none of it carries over to the next one. */
    public static void reset() {
        isAdmin = false;
        serverDataReceived = false;
        targetPlayerName = "";
        for (Toggle t : Toggle.values()) {
            sVals[t.ordinal()] = t.defaultValue;
            sAllows[t.ordinal()] = Defaults.ALLOW;
            pValsEncoded[t.ordinal()] = 0;
        }
        ClientConfigManager.resetAllowed();
    }

    /** True for the server's hidden replies, which are handled here instead of shown in chat. */
    public static boolean isSyncMessage(String text) {
        return CommandLogic.isReply(text);
    }

    public static void handleDataResponse(String msg) {
        Minecraft client = Minecraft.getMinecraft();
        client.addScheduledTask(() -> {
            try {
                if (msg.startsWith(CommandLogic.REPLY_PERM)) {
                    isAdmin = msg.substring(CommandLogic.REPLY_PERM.length()).trim().equals("1");
                    return;
                }

                if (msg.startsWith(CommandLogic.REPLY_GLOBAL)) {
                    int mask = Integer.parseInt(msg.substring(CommandLogic.REPLY_GLOBAL.length()).trim());
                    serverDataReceived = true;
                    for (int i = 0; i < Toggle.COUNT; i++) {
                        sVals[i] = (mask & (1 << (i * 2))) != 0;
                        sAllows[i] = (mask & (1 << (i * 2 + 1))) != 0;
                    }
                    updateClientAllowances();
                }

                if (msg.startsWith(CommandLogic.REPLY_DATA)) {
                    String[] parts = msg.split(" ");
                    if (parts.length < 3) return;
                    int mask = Integer.parseInt(parts[2]);
                    for (int i = 0; i < Toggle.COUNT; i++) {
                        pValsEncoded[i] = (mask >> (i * 2)) & 3;
                    }
                }

                if (msg.startsWith(CommandLogic.REPLY_OPEN_GUI)) {
                    client.displayGuiScreen(AutoPickupConfigScreen.create(null));
                }
            } catch (NumberFormatException e) {
                // Only the mask parsing can fail here; the screen opens in its own task.
                AutoPickupCommon.LOGGER.warn("Malformed AutoPickup server reply: {}", msg, e);
            }
        });
    }

    private static void updateClientAllowances() {
        for (Toggle t : Toggle.values()) ClientConfigManager.setAllowed(t, sAllows[t.ordinal()]);
    }
}
