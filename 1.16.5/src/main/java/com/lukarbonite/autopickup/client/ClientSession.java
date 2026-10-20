package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.core.CommandLogic;
import com.lukarbonite.autopickup.core.Toggle;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.TextComponent;

/**
 * Join, disconnect, keybind and chat handling shared by this version's loader entry points, which
 * only forward their own events here.
 */
public final class ClientSession {

    private ClientSession() {}

    private static boolean pendingSync = false;

    /** The player joined a world or server: load its profile and sync once the server can be asked. */
    public static void onJoin() {
        ClientConfigManager.updateConnection();
        pendingSync = true;
    }

    /** The player left: back to the default profile, and forget everything that server said. */
    public static void onDisconnect() {
        ClientConfigManager.updateConnection(); // Reverts to default
        pendingSync = false;
        ClientSyncHandler.reset();
    }

    /** Every client tick: the pending join-time sync and the master-toggle keybind. */
    public static void onClientTick(Minecraft client) {
        // The command tree arrives just after the player; wait for it so the check below can see it.
        if (pendingSync && client.player != null && ClientNetworkManager.commandTreeReceived()) {
            pendingSync = false;
            if (ClientNetworkManager.serverHasMod()) {
                ClientNetworkManager.sendConfig();
                // Ask for permission and the global config on join so both are cached before the menu opens
                ClientNetworkManager.sendCommand("autopickup check_perm");
                ClientNetworkManager.sendCommand("autopickup query_global");
            }
        }

        KeyMapping key = AutoPickupKeyBindings.toggleMaster;
        while (key != null && key.consumeClick()) {
            if (client.player != null) toggleMaster(client);
        }
    }

    /** A chat message arrived. True if it was one of the server's hidden replies, which callers then hide. */
    public static boolean onChat(String text) {
        if (!CommandLogic.isReply(text)) return false;
        ClientSyncHandler.handleDataResponse(text);
        return true;
    }

    private static void toggleMaster(Minecraft client) {
        if (ClientConfigManager.isAllowed(Toggle.MASTER)) {
            ClientConfigManager.getProfile().set(Toggle.MASTER, !ClientConfigManager.isEnabled(Toggle.MASTER));
            ClientConfigManager.save();
            ClientNetworkManager.sendConfig();
            message(client, "AutoPickup Master Toggled: " + ClientConfigManager.isEnabled(Toggle.MASTER), ChatFormatting.YELLOW);
        } else {
            message(client, "The server does not allow changing the AutoPickup Master preference.", ChatFormatting.RED);
        }
    }

    private static void message(Minecraft client, String text, ChatFormatting color) {
        client.player.displayClientMessage(new TextComponent(text).withStyle(color), false);
    }
}
