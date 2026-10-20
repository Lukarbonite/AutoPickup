package com.lukarbonite.autopickup.client;

import com.lukarbonite.autopickup.client.ClientSession;
import com.lukarbonite.autopickup.AutoPickupCommon;
import com.lukarbonite.autopickup.client.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = AutoPickupCommon.MOD_ID, value = Dist.CLIENT)
public final class AutoPickupNeoForgeClient {

    static final KeyMapping KEY_TOGGLE_AUTOPICKUP_MASTER = new KeyMapping(
            "key.autopickup.toggle_master",
            GLFW.GLFW_KEY_SEMICOLON,
            "key.categories.autopickup"
    );

    static {
        if (ModList.get().isLoaded("yet_another_config_lib_v3")) {
            ClientSyncHandler.yaclScreenFactory = () -> AutoPickupYACLConfigScreen.create(null);
        }
        AutoPickupKeyBindings.toggleMaster = KEY_TOGGLE_AUTOPICKUP_MASTER;
    }

    /** Called from AutoPickupNeoForge on the MOD bus to register the key mapping. */
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KEY_TOGGLE_AUTOPICKUP_MASTER);
    }

    // Client-side connection events. PlayerEvent.PlayerLoggedIn/OutEvent are fired by the server,
    // so on a client they only ever came from the integrated server: the join-time sync never ran
    // when connecting to a dedicated server.
    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        ClientSession.onJoin();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientSession.onDisconnect();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientSession.onClientTick(Minecraft.getInstance());
    }

    public static void registerConfigScreens(ModContainer modContainer) {
        if (ModList.get().isLoaded("yet_another_config_lib_v3")) {
            modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                    (container, parentScreen) -> AutoPickupYACLConfigScreen.create(parentScreen));
        } else {
            modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                    (container, parentScreen) -> AutoPickupConfigScreen.create(parentScreen));
        }
    }

    @SubscribeEvent
    public static void onChatReceived(ClientChatReceivedEvent event) {
        if (ClientSession.onChat(event.getMessage().getString())) event.setCanceled(true);
    }
}
