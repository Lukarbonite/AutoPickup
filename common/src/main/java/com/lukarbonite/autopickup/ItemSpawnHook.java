package com.lukarbonite.autopickup;

import com.lukarbonite.autopickup.platform.VersionHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

/**
 * What happens when an entity is added to a server world, for drops that mods spawn directly instead
 * of through block loot (Tree Harvester, vein miners, falling trees). Each version's ServerLevelMixin
 * only injects into {@code ServerLevel.addFreshEntity} and calls in here.
 */
public final class ItemSpawnHook {

    private ItemSpawnHook() {}

    /** Items with this tag spawn first and are picked up at TAIL, so other mods can react to them first. */
    public static final String DELAYED_TAG = "autopickup_delayed";

    /**
     * HEAD of {@code addFreshEntity}. Returns true if the item went to a player whole and the spawn
     * should be cancelled; an item picked up only in part spawns with the remainder.
     */
    public static boolean beforeSpawn(ServerLevel level, Entity entity) {
        VersionHelper vh = VersionHelper.INSTANCE;

        // Track FallingBlockEntity additions caused by block-breaking mods (e.g. FallingTree FALL_BLOCK
        // mode). FallingTree calls level.addFreshEntity() directly rather than FallingBlockEntity.fall(),
        // so this is the only guaranteed interception point.
        if (entity instanceof FallingBlockEntity) {
            FallingBlockEntity fbe = (FallingBlockEntity) entity;
            Player breaker = AutoPickupApi.getBlockBreaker();
            if (breaker == null) {
                // FallingTree schedules animation per-tick, so entities often spawn after blockBreaker
                // is cleared and the session has expired. Fall back to pre-registered positions.
                breaker = AutoPickupSessions.getAndRemovePendingFallOwner(fbe.blockPosition());
            }
            if (breaker != null) {
                AutoPickupSessions.trackFallingBlock(fbe.getId(), breaker);
            }
            return false; // never intercept FallingBlockEntity as an item pickup
        }

        if (!(entity instanceof ItemEntity)) return false;
        ItemEntity item = (ItemEntity) entity;

        // Allow "delayed" items to spawn so other mods (Tree Harvester) can react to them first.
        if (vh.entityTags(entity).contains(DELAYED_TAG)) return false;

        // Skip items with an owner: player hand-drops, entity-produced items (e.g., chicken eggs)
        if (vh.hasThrower(item)) return false;

        // Items a player-killed mob or its corpse spawns directly (Butchery carcasses, leads) are mob loot.
        if (MobDeathDrops.capture(item, level)) return true;

        Player owner = findOwner(item, true);
        if (owner == null || !canPickUp(owner)) return false;

        List<ItemStack> remaining = AutoPickupApi.tryPickup(owner, Collections.singletonList(item.getItem()));
        if (remaining.isEmpty()) return true;

        // Some items remain (e.g., inventory full): the spawn goes ahead with the smaller stack.
        item.setItem(remaining.get(0));
        return false;
    }

    /**
     * TAIL of {@code addFreshEntity}: picks up a delayed item now that other mods have had their
     * chance to react to it spawning.
     */
    public static void afterSpawn(Entity entity) {
        VersionHelper vh = VersionHelper.INSTANCE;
        if (!(entity instanceof ItemEntity) || !vh.entityTags(entity).contains(DELAYED_TAG)) return;
        ItemEntity item = (ItemEntity) entity;

        // If the item is dead or empty, another mod (Tree Harvester) consumed it.
        if (!item.isAlive() || item.getItem().isEmpty()) return;

        Player owner = findOwner(item, false);
        if (owner == null || !canPickUp(owner)) return;

        List<ItemStack> remaining = AutoPickupApi.tryPickup(owner, Collections.singletonList(item.getItem()));
        if (remaining.isEmpty()) {
            vh.discard(item);
        } else {
            item.setItem(remaining.get(0));
            item.removeTag(DELAYED_TAG);
        }
    }

    /**
     * The player a directly spawned item belongs to, or null: the tight drop context first, then the
     * same-tick radius, then anything on the player's own break stack, and (before the spawn only)
     * an active right-click use interaction.
     */
    private static Player findOwner(ItemEntity item, boolean includeUseContext) {
        Vec3 spawnPos = new Vec3(item.getX(), item.getY(), item.getZ());

        // Only intercept if we are within an active player drop-context
        Player owner = AutoPickupSessions.findOwnerInDropContext(spawnPos);

        // Same-tick tiny-radius fallback if no active drop context matched (for mods that spawn ItemEntity directly)
        if (owner == null) owner = AutoPickupSessions.findOwnerSameTickTight(spawnPos);

        // On-stack fallback: anything spawned synchronously during the player's own break or use action.
        if (owner == null) owner = AutoPickupSessions.currentBreakOwner();

        // Wider fallback during active right-click use interactions (e.g. RightClickHarvest, sugarcane, cacti).
        if (owner == null && includeUseContext) owner = AutoPickupSessions.findOwnerInUseContext(spawnPos);

        return owner;
    }

    private static boolean canPickUp(Player owner) {
        return !owner.isSpectator() && AutoPickupApi.isMasterEnabled(owner) && AutoPickupApi.isBlocksEnabled(owner);
    }
}
