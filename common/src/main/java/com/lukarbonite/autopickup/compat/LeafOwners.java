package com.lukarbonite.autopickup.compat;

import net.minecraft.core.BlockPos;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which player's tree each leaf belongs to, for tree mods that break the leaves on later ticks, after
 * the player's own break call has returned. Kept beside the mod's data rather than inside it, and
 * expired by server ticks, so nothing outlives the tree it was recorded for.
 */
public final class LeafOwners {

    /** FallingTree's leaves, from the tree's parts and from falling leaves that landed. */
    public static final LeafOwners FALLING_TREE = new LeafOwners();
    /** The leaves TreeHarvester queues for decay when a tree is cut. */
    public static final LeafOwners TREE_HARVESTER = new LeafOwners();

    /** How long a leaf stays attributed: 30 seconds, as FallingTree's tracker kept it before. */
    private static final int EXPIRY_TICKS = 600;

    private static long tick = 0;

    private static final class Entry {
        final UUID owner;
        final long expiryTick;

        Entry(UUID owner, long expiryTick) {
            this.owner = owner;
            this.expiryTick = expiryTick;
        }
    }

    private final Map<BlockPos, Entry> entries = new ConcurrentHashMap<>();

    private LeafOwners() {}

    public void track(BlockPos pos, UUID owner) {
        entries.put(pos.immutable(), new Entry(owner, tick + EXPIRY_TICKS));
    }

    /** The leaf's owner, or null. Keeps the entry, for mods that may visit the same leaf again. */
    public UUID peek(BlockPos pos) {
        Entry e = entries.get(pos);
        return e == null || tick > e.expiryTick ? null : e.owner;
    }

    /** The leaf's owner, or null. Removes the entry, for a leaf that is gone once its drops are taken. */
    public UUID take(BlockPos pos) {
        Entry e = entries.remove(pos);
        return e == null || tick > e.expiryTick ? null : e.owner;
    }

    /** Called at the end of every server tick: ages and prunes every tracker. */
    public static void onServerTickEnd() {
        tick++;
        FALLING_TREE.prune();
        TREE_HARVESTER.prune();
    }

    private void prune() {
        if (!entries.isEmpty()) entries.values().removeIf(e -> tick > e.expiryTick);
    }
}
