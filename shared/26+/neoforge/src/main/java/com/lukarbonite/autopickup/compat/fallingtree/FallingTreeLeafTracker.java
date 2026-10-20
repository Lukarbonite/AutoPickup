package com.lukarbonite.autopickup.compat.fallingtree;

import com.lukarbonite.autopickup.compat.LeafOwners;
import fr.rakambda.fallingtree.common.tree.TreePart;
import fr.rakambda.fallingtree.common.tree.TreePartType;
import net.minecraft.core.BlockPos;

import java.util.Collection;
import java.util.UUID;

/** FallingTree's leaves and their tree's player, kept in {@link LeafOwners#FALLING_TREE}. */
public class FallingTreeLeafTracker {

    public static void trackLeaves(Collection<TreePart> parts, UUID playerUUID) {
        for (TreePart part : parts) {
            TreePartType type = part.treePartType();
            if (type == TreePartType.LEAF || type == TreePartType.LEAF_NEED_BREAK) {
                LeafOwners.FALLING_TREE.track((BlockPos) part.blockPos().getRaw(), playerUUID);
            }
        }
    }

    public static void trackPos(BlockPos pos, UUID playerUUID) {
        LeafOwners.FALLING_TREE.track(pos, playerUUID);
    }

    public static UUID findOwner(BlockPos pos) {
        return LeafOwners.FALLING_TREE.take(pos);
    }
}
