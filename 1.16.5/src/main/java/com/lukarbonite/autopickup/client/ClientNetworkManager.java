package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.core.Toggle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

public final class ClientNetworkManager {

    private ClientNetworkManager() {}

    /**
     * Builds a bit-mask from the current client profile and sends it to the server
     * via the {@code ap_config_sync} command tunnel.
     */
    public static void sendConfig() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !serverHasMod()) return;

        int mask = 0;
        for (Toggle t : Toggle.values()) {
            if (ClientConfigManager.isEnabled(t)) mask |= t.bit();
        }

        sendCommand("ap_config_sync " + mask);
    }

    /**
     * Runs a command as the local player. 1.16.5 has no serverbound command packet (that arrived in
     * 1.19; the 1.13 commands packet only sends the command tree to the client for completion), so
     * commands are sent as a chat message with a leading slash, exactly as typing them would.
     */
    public static void sendCommand(String command) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.chat("/" + command);
        }
    }

    /** True once the server has sent its command tree, which happens just after joining. */
    public static boolean commandTreeReceived() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && !connection.getCommands().getRoot().getChildren().isEmpty();
    }

    /**
     * True if the server has AutoPickup, read from its command tree. Without the mod every command
     * sent here would only print "Unknown command" in the player's chat.
     */
    public static boolean serverHasMod() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.getCommands().getRoot().getChild("ap_config_sync") != null;
    }
}
