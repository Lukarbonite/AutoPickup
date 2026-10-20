package com.lukarbonite.autopickup.compat.treeharvester.natamus;

import com.lukarbonite.autopickup.AutoPickupApi;
import com.lukarbonite.autopickup.compat.TreeHarvester;
import com.natamus.treeharvester_common_neoforge.config.ConfigHandler;
import com.natamus.treeharvester_common_neoforge.data.Variables;
import com.natamus.treeharvester_common_neoforge.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import oshi.util.tuples.Triplet;

import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Plants saplings from a TreeHarvester-felled tree into the spots TreeHarvester left for them,
 * before AutoPickup puts them in the inventory, as TreeHarvester would have from the ground.
 */
public final class SaplingReplanter implements AutoPickupApi.PickupHandler {

    @SuppressWarnings("unchecked")
    @Override
    public void beforeInsert(Player player, List<ItemStack> drops) {
        if (player.level().isClientSide() || !ConfigHandler.replaceSaplingOnTreeHarvest) {
            return;
        }

        Date now = new Date();
        Iterable<Triplet<Date, BlockPos, CopyOnWriteArrayList<BlockPos>>> positions = Variables.saplingPositions;

        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            Item item = stack.getItem();
            if (!(item instanceof BlockItem blockItem)) continue;
            Block block = blockItem.getBlock();
            if (!Util.isSapling(block)) continue;

            for (Triplet<Date, BlockPos, CopyOnWriteArrayList<BlockPos>> triplet : positions) {
                long ms = now.getTime() - triplet.getA().getTime();
                if (ms > TreeHarvester.SAPLING_POSITION_EXPIRY_MS) {
                    Variables.saplingPositions.remove(triplet);
                    continue;
                }
                CopyOnWriteArrayList<BlockPos> lowerLogs = triplet.getC();
                for (BlockPos lowerLog : lowerLogs) {
                    if (stack.getCount() > 0) {
                        player.level().setBlock(lowerLog, block.defaultBlockState(), 3);
                        stack.shrink(1);
                        lowerLogs.remove(lowerLog);
                    }
                }
                if (lowerLogs.isEmpty()) Variables.saplingPositions.remove(triplet);
                if (stack.isEmpty()) break;
            }
        }
    }
}
