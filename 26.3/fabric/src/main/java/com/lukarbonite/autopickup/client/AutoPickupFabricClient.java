package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.AutoPickupCommon;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class AutoPickupFabricClient implements ClientModInitializer {

    private static final KeyMapping.Category AUTOPICKUP_CATEGORY =
            KeyMapping.Category.register(
                    Identifier.fromNamespaceAndPath(AutoPickupCommon.MOD_ID, "key.categories.autopickup")
            );

    private static final KeyMapping KEY_TOGGLE_AUTOPICKUP_MASTER = KeyMappingHelper.registerKeyMapping(
            new KeyMapping(
                    "key.autopickup.toggle_master",
                    InputConstants.KEY_SEMICOLON,
                    AUTOPICKUP_CATEGORY
            )
    );

    static {
        AutoPickupKeyBindings.toggleMaster = KEY_TOGGLE_AUTOPICKUP_MASTER;
    }

    @Override
    public void onInitializeClient() {
        // Handle Connection Switching (Profiles)
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ClientSession.onJoin();
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientSession.onDisconnect();
        });

        // Sync Packet Tunnel + Keybind Handling
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientSession.onClientTick(client);
        });

        // Chat Interception for Data Query, Permissions, and Global Config
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            return !ClientSession.onChat(message.getString());
        });
    }
}