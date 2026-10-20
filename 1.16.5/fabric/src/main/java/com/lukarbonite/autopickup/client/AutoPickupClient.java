package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.client.ClientSession;
import com.lukarbonite.autopickup.client.AutoPickupKeyBindings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * The server's hidden sync replies are intercepted by {@code ChatInterceptMixin} in the shared
 * 1.16.5 sources, since Fabric API for 1.16 has no chat receive event.
 */
public class AutoPickupClient implements ClientModInitializer {

    private static final KeyMapping KEY_TOGGLE_AUTOPICKUP_MASTER = KeyBindingHelper.registerKeyBinding(
            new KeyMapping(
                    "key.autopickup.toggle_master",
                    GLFW.GLFW_KEY_SEMICOLON,
                    "key.categories.autopickup"
            )
    );

    static {
        AutoPickupKeyBindings.toggleMaster = KEY_TOGGLE_AUTOPICKUP_MASTER;
    }

    @Override
    public void onInitializeClient() {
        // 1. Handle Connection Switching (Profiles)
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ClientSession.onJoin();
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientSession.onDisconnect();
        });

        // 2. Sync Packet Tunnel + Keybind handling
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientSession.onClientTick(client);
        });
    }
}
