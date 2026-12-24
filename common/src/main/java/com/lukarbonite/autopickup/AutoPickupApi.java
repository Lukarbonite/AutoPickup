package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.core.Mending;
import com.lukarbonite.autopickup.core.Settings;
import com.lukarbonite.autopickup.platform.VersionHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Mojang-mapped entry points for the pickup logic (1.16.5 and up). Setting resolution and the
 * Mending math live in core/, so 1.12.2's MCP-mapped copy of this class shares them.
 */
public final class AutoPickupApi {

    // The player the innermost compat scope (TreeHarvester, FallingTree, VeinMiner) is breaking for.
    // A stack, so a nested scope (FallingTree's BlockBreakListenerMixin around TreeBreakingHandlerMixin)
    // gives the outer player back when it ends instead of wiping it. A list rather than an ArrayDeque,
    // which rejects null, so every set stays matched by a clear even if a caller passes null.
    private static final ThreadLocal<List<Player>> blockBreakers = ThreadLocal.withInitial(ArrayList::new);

    /** Starts a scope; pair it with {@link #clearBlockBreaker()} on every path. */
    public static void setBlockBreaker(Player player) { blockBreakers.get().add(player); }

    /** Ends the innermost scope, restoring the one around it. */
    public static void clearBlockBreaker() {
        List<Player> stack = blockBreakers.get();
        if (!stack.isEmpty()) stack.remove(stack.size() - 1);
    }

    public static Player getBlockBreaker() {
        List<Player> stack = blockBreakers.get();
        return stack.isEmpty() ? null : stack.get(stack.size() - 1);
    }

    /** Drops every scope on this thread: the end-of-tick safety net for a clear a throw skipped. */
    public static void resetBlockBreakers() { blockBreakers.get().clear(); }

    public static boolean isMasterEnabled(Player player) { return Settings.isMasterEnabled(player.getUUID()); }
    public static boolean isBlocksEnabled(Player player) { return Settings.isBlocksEnabled(player.getUUID()); }
    public static boolean isBlockXpEnabled(Player player) { return Settings.isBlockXpEnabled(player.getUUID()); }
    public static boolean isMobLootEnabled(Player player) { return Settings.isMobLootEnabled(player.getUUID()); }
    public static boolean isMobXpEnabled(Player player) { return Settings.isMobXpEnabled(player.getUUID()); }
    public static boolean isSplitMobLootEnabled(Player player) { return Settings.isSplitMobLootEnabled(player.getUUID()); }
    public static boolean isSplitMobXpEnabled(Player player) { return Settings.isSplitMobXpEnabled(player.getUUID()); }

    public static List<ItemStack> tryPickup(Player player, List<ItemStack> drops) {
        Level world = VersionHelper.INSTANCE.getLevel(player);
        if (world.isClientSide() || !(world instanceof ServerLevel) || player.isSpectator()
                || !isMasterEnabled(player) || !isBlocksEnabled(player)) {
            return drops;
        }
        return insertDrops(player, drops);
    }

    public static List<ItemStack> tryPickupFromMob(Player player, List<ItemStack> drops) {
        Level world = VersionHelper.INSTANCE.getLevel(player);
        if (world.isClientSide() || !(world instanceof ServerLevel) || player.isSpectator()
                || !isMasterEnabled(player) || !isMobLootEnabled(player)) {
            return drops;
        }
        return insertDrops(player, drops);
    }

    /**
     * A hook for optional mods into every pickup, registered from each loader's mod init only when
     * that mod is installed (see each loader's {@code CompatHandlers}).
     */
    public interface PickupHandler {
        /** Sees all of one pickup's drops before any reach the inventory, and may shrink them. */
        default void beforeInsert(Player player, List<ItemStack> drops) {}

        /** Offered each stack before the player's inventory; returns what it did not take. */
        default ItemStack insert(Player player, ItemStack stack) { return stack; }
    }

    private static final List<PickupHandler> pickupHandlers = new CopyOnWriteArrayList<>();

    public static void registerPickupHandler(PickupHandler handler) {
        pickupHandlers.add(handler);
    }

    private static List<ItemStack> insertDrops(Player player, List<ItemStack> drops) {
        for (PickupHandler handler : pickupHandlers) handler.beforeInsert(player, drops);

        List<ItemStack> unpicked = new ArrayList<>();
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            for (PickupHandler handler : pickupHandlers) {
                stack.setCount(handler.insert(player, stack.copy()).getCount());
                if (stack.isEmpty()) break;
            }
            if (stack.isEmpty()) continue; // A handler took all of it
            Inventory inventory = VersionHelper.INSTANCE.getInventory(player);
            if (player.isCreative())
            {
                addInCreative(inventory, stack);
            }
            else
            {
                inventory.add(stack);
            }
            if (!stack.isEmpty())
            {
                unpicked.add(stack);
            }
        }
        return unpicked;
    }

    /** Creative inventories delete whatever does not fit, so this only hands over what does. */
    private static void addInCreative(Inventory inventory, ItemStack stack) {
        while (!stack.isEmpty() && (inventory.getFreeSlot() != -1 || inventory.getSlotWithRemainingSpace(stack) != -1))
        {
            inventory.add(stack.split(1));
        }
    }

    public static void tryPickupMobExperience(Player player, int experience) {
        if (!isMasterEnabled(player) || !isMobXpEnabled(player)) return;
        giveExperience(player, experience);
    }

    /** Gives XP, repairing Mending items first. Checks no settings; callers do. */
    static void giveExperience(Player player, int experience) {
        Level world = VersionHelper.INSTANCE.getLevel(player);
        if (experience <= 0 || world.isClientSide() || !(world instanceof ServerLevel)) return;
        ServerLevel serverLevel = (ServerLevel) world;

        VersionHelper vh = VersionHelper.INSTANCE;

        List<ItemStack> mendable = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (vh.isArmorOrHandSlot(slot)) {
                ItemStack stack = player.getItemBySlot(slot);
                if (!stack.isEmpty() && stack.isDamaged() && vh.hasMending(stack, serverLevel)) {
                    mendable.add(stack);
                }
            }
        }

        experience = Mending.repair(experience, mendable, bound -> player.getRandom().nextInt(bound),
                ItemStack::getDamageValue, ItemStack::setDamageValue);

        if (experience > 0) player.giveExperiencePoints(experience);
    }
}
