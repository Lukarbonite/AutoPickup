package com.lukarbonite.autopickup.compat;

import com.lukarbonite.autopickup.AutoPickupApi;
import com.lukarbonite.autopickup.compat.travelersbackpack.AutoPickupTBBridge;
import com.lukarbonite.autopickup.platform.PlatformHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Registers the pickup handlers for the optional mods that are installed. Called once from mod init. */
public final class CompatHandlers {

    private CompatHandlers() {}

    public static void register() {
        PlatformHelper platform = PlatformHelper.get();
        if (platform.isModLoadedEarly("travelersbackpack")) {
            AutoPickupApi.registerPickupHandler(new AutoPickupApi.PickupHandler() {
                @Override
                public ItemStack insert(Player player, ItemStack stack) {
                    try {
                        return AutoPickupTBBridge.insertIntoTB(player, stack);
                    } catch (NoClassDefFoundError | Exception e) {
                        return stack; // An incompatible Traveler's Backpack version: leave the stack to the inventory
                    }
                }
            });
        }
        if (platform.isModLoadedEarly("treeharvester")) {
            // TreeHarvester 9.5 moved from com.natamus to com.serilum: use the copy matching the installed jar
            if (classExists("com/natamus/treeharvester_common_neoforge/config/ConfigHandler.class")) {
                AutoPickupApi.registerPickupHandler(new com.lukarbonite.autopickup.compat.treeharvester.natamus.SaplingReplanter());
            } else if (classExists("com/serilum/treeharvester_common_neoforge/config/ConfigHandler.class")) {
                AutoPickupApi.registerPickupHandler(new com.lukarbonite.autopickup.compat.treeharvester.serilum.SaplingReplanter());
            }
        }
    }

    private static boolean classExists(String resourcePath) {
        return CompatHandlers.class.getClassLoader().getResource(resourcePath) != null;
    }
}
