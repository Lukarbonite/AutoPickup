package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.compat.CompatHandlers;
import com.lukarbonite.autopickup.client.AutoPickupNeoForgeClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * NeoForge entry point — thin wrapper only.
 * All logic lives in {@link AutoPickupCommon}; platform services are resolved via
 * {@code NeoForgePlatformHelper} (registered as a {@code META-INF/services} provider).
 */
@Mod(AutoPickupCommon.MOD_ID)
public class AutoPickupNeoForge {

    public AutoPickupNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        AutoPickupCommon.init();
        CompatHandlers.register(); // Pickup handlers for optional mods that are installed
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(this::onServerStopping);
        // Client-only setup. Must be gated behind a dist check so the client class
        // (and its client-only signatures) is never referenced/loaded on a server.
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            modEventBus.addListener(AutoPickupNeoForgeClient::onRegisterKeyMappings);
            AutoPickupNeoForgeClient.registerConfigScreens(modContainer);
        }
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        AutoPickupCommand.register(event.getDispatcher());
    }

    private void onServerStarted(ServerStartedEvent event) {
        WorldConfigs.load(event.getServer());
    }

    private void onServerStopping(ServerStoppingEvent event) {
        AutoPickupConfig.getInstance().save();
        PlayerConfigs.save();
    }
}
