package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.core.Toggle;
import net.minecraft.client.Minecraft;

public final class ClientNetworkManager {

    private ClientNetworkManager() {}

    /**
     * Builds a bit-mask from the current client profile and sends it to the server
     * via the {@code ap_config_sync} command tunnel.
     */
    public static void sendConfig() {
        if (Minecraft.getMinecraft().player == null) return;

        int mask = 0;
        for (Toggle t : Toggle.values()) {
            if (ClientConfigManager.isEnabled(t)) mask |= t.bit();
        }

        sendCommand("ap_config_sync " + mask);
    }

    /** Runs a command as the local player: sent as a chat message with a leading slash, as typing it would. */
    public static void sendCommand(String command) {
        Minecraft client = Minecraft.getMinecraft();
        if (client.player != null) {
            client.player.sendChatMessage("/" + command);
        }
    }
}
