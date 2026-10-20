package com.lukarbonite.autopickup.compat.treeharvester.serilum;

import com.lukarbonite.autopickup.AutoPickupApi;
import com.lukarbonite.autopickup.compat.TreeHarvester;
import com.serilum.treeharvester_common_fabric.config.ConfigHandler;
import com.serilum.treeharvester_common_fabric.data.Variables;
import com.serilum.treeharvester_common_fabric.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import oshi.util.tuples.Quartet;
import oshi.util.tuples.Triplet;

import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Plants saplings from a TreeHarvester-felled tree into the spots TreeHarvester left for them,
 * before AutoPickup puts them in the inventory, as TreeHarvester would have from the ground.
 *
 * <p>TreeHarvester 9.5 stores each spot as a {@code Triplet<Date, BlockPos, lower logs>}; 10.3 adds
 * the felled tree's log block as a fourth value and only replants saplings of that tree there, so
 * this does the same.
 */
public final class SaplingReplanter implements AutoPickupApi.PickupHandler {

    @SuppressWarnings("unchecked")
    @Override
    public void beforeInsert(Player player, List<ItemStack> drops) {
        if (player.level().isClientSide() || !ConfigHandler.replaceSaplingOnTreeHarvest) {
            return;
        }

        Date now = new Date();

        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;

            Item item = stack.getItem();
            if (!(item instanceof BlockItem blockItem)) continue;

            Block block = blockItem.getBlock();
            if (!Util.isSapling(block)) continue;

            // Try to plant the intercepted sapling in pending TreeHarvester spots
            for (Object spot : Variables.saplingPositions) {
                Date placed;
                CopyOnWriteArrayList<BlockPos> lowerLogs;
                if (spot instanceof Quartet) {
                    Quartet<Date, BlockPos, CopyOnWriteArrayList<BlockPos>, Block> quartet =
                            (Quartet<Date, BlockPos, CopyOnWriteArrayList<BlockPos>, Block>) spot;
                    if (!Util.isSaplingOfTree(player.level(), block, quartet.getD())) continue;
                    placed = quartet.getA();
                    lowerLogs = quartet.getC();
                } else if (spot instanceof Triplet) {
                    Triplet<Date, BlockPos, CopyOnWriteArrayList<BlockPos>> triplet =
                            (Triplet<Date, BlockPos, CopyOnWriteArrayList<BlockPos>>) spot;
                    placed = triplet.getA();
                    lowerLogs = triplet.getC();
                } else {
                    continue;
                }

                // Past TreeHarvester's own expiry it will not replant here either, so clean it up.
                if (now.getTime() - placed.getTime() > TreeHarvester.SAPLING_POSITION_EXPIRY_MS) {
                    Variables.saplingPositions.remove(spot);
                    continue;
                }

                for (BlockPos lowerLog : lowerLogs) {
                    if (stack.getCount() > 0) {
                        // Plant it and shrink the stack being picked up
                        player.level().setBlock(lowerLog, block.defaultBlockState(), 3);
                        stack.shrink(1);
                        lowerLogs.remove(lowerLog);
                    }
                }

                if (lowerLogs.isEmpty()) {
                    Variables.saplingPositions.remove(spot);
                }

                // If this sapling stack is exhausted, move on to the next dropped item
                if (stack.isEmpty()) break;
            }
        }
    }
}
