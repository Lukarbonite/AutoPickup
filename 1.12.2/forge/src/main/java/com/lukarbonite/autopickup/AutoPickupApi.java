package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.core.Mending;
import com.lukarbonite.autopickup.core.Settings;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.List;

/**
 * MCP-mapped entry points for the pickup logic on 1.12.2. Mirrors common/'s Mojang-mapped
 * {@code AutoPickupApi}; setting resolution and the Mending math are shared through core/.
 */
public final class AutoPickupApi {

    // The player the innermost compat scope (TreeHarvester, FallingTree, VeinMiner) is breaking for.
    // A stack, so a nested scope (FallingTree's BlockBreakListenerMixin around TreeBreakingHandlerMixin)
    // gives the outer player back when it ends instead of wiping it. A list rather than an ArrayDeque,
    // which rejects null, so every set stays matched by a clear even if a caller passes null.
    private static final ThreadLocal<List<EntityPlayer>> blockBreakers = ThreadLocal.withInitial(ArrayList::new);

    /** Starts a scope; pair it with {@link #clearBlockBreaker()} on every path. */
    public static void setBlockBreaker(EntityPlayer player) { blockBreakers.get().add(player); }

    /** Ends the innermost scope, restoring the one around it. */
    public static void clearBlockBreaker() {
        List<EntityPlayer> stack = blockBreakers.get();
        if (!stack.isEmpty()) stack.remove(stack.size() - 1);
    }

    public static EntityPlayer getBlockBreaker() {
        List<EntityPlayer> stack = blockBreakers.get();
        return stack.isEmpty() ? null : stack.get(stack.size() - 1);
    }

    /** Drops every scope on this thread: the end-of-tick safety net for a clear a throw skipped. */
    public static void resetBlockBreakers() { blockBreakers.get().clear(); }

    public static boolean isMasterEnabled(EntityPlayer player) { return Settings.isMasterEnabled(player.getUniqueID()); }
    public static boolean isBlocksEnabled(EntityPlayer player) { return Settings.isBlocksEnabled(player.getUniqueID()); }
    public static boolean isBlockXpEnabled(EntityPlayer player) { return Settings.isBlockXpEnabled(player.getUniqueID()); }
    public static boolean isMobLootEnabled(EntityPlayer player) { return Settings.isMobLootEnabled(player.getUniqueID()); }
    public static boolean isMobXpEnabled(EntityPlayer player) { return Settings.isMobXpEnabled(player.getUniqueID()); }
    public static boolean isSplitMobLootEnabled(EntityPlayer player) { return Settings.isSplitMobLootEnabled(player.getUniqueID()); }
    public static boolean isSplitMobXpEnabled(EntityPlayer player) { return Settings.isSplitMobXpEnabled(player.getUniqueID()); }

    public static List<ItemStack> tryPickup(EntityPlayer player, List<ItemStack> drops) {
        World world = player.world;
        if (world.isRemote || !(world instanceof WorldServer) || player.isSpectator()
                || !isMasterEnabled(player) || !isBlocksEnabled(player)) {
            return drops;
        }
        return insertDrops(player, drops);
    }

    public static List<ItemStack> tryPickupFromMob(EntityPlayer player, List<ItemStack> drops) {
        World world = player.world;
        if (world.isRemote || !(world instanceof WorldServer) || player.isSpectator()
                || !isMasterEnabled(player) || !isMobLootEnabled(player)) {
            return drops;
        }
        return insertDrops(player, drops);
    }

    private static List<ItemStack> insertDrops(EntityPlayer player, List<ItemStack> drops) {
        List<ItemStack> unpicked = new ArrayList<>();
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            // Both shrink the stack by what was stored, like Inventory.add on newer versions.
            if (player.isCreative())
            {
                addInCreative(player.inventory, stack);
            }
            else
            {
                player.inventory.addItemStackToInventory(stack);
            }
            if (!stack.isEmpty())
            {
                unpicked.add(stack);
            }
        }
        return unpicked;
    }

    /** Creative inventories delete whatever does not fit, so this only hands over what does. */
    private static void addInCreative(InventoryPlayer inventory, ItemStack stack) {
        while (!stack.isEmpty() && (inventory.getFirstEmptyStack() != -1 || inventory.storeItemStack(stack) != -1))
        {
            inventory.addItemStackToInventory(stack.splitStack(1));
        }
    }

    public static void tryPickupMobExperience(EntityPlayer player, int experience) {
        if (!isMasterEnabled(player) || !isMobXpEnabled(player)) return;
        giveExperience(player, experience);
    }

    /** Gives XP, repairing Mending items first. Checks no settings; callers do. */
    static void giveExperience(EntityPlayer player, int experience) {
        if (experience <= 0 || player.world.isRemote) return;

        List<ItemStack> mendable = new ArrayList<>();
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            ItemStack stack = player.getItemStackFromSlot(slot);
            if (!stack.isEmpty() && stack.isItemDamaged()
                    && EnchantmentHelper.getEnchantmentLevel(Enchantments.MENDING, stack) > 0) {
                mendable.add(stack);
            }
        }

        experience = Mending.repair(experience, mendable, bound -> player.getRNG().nextInt(bound),
                ItemStack::getItemDamage, ItemStack::setItemDamage);

        if (experience > 0) player.addExperience(experience);
    }
}
