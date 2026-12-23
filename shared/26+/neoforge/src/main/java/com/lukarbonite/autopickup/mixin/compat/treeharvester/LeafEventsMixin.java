package com.lukarbonite.autopickup.mixin.compat.treeharvester;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.UUID;
import com.lukarbonite.autopickup.compat.LeafOwners;
import com.lukarbonite.autopickup.AutoPickupApi;
import com.lukarbonite.autopickup.AutoPickupSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

// One mixin for both TreeHarvester packages (it moved from com.natamus to com.serilum in 9.5).
// @Pseudo: only the installed one exists; the mixin plugin also skips the other by name.
@Pseudo
@Mixin(targets = {"com.natamus.treeharvester_common_neoforge.events.LeafEvents", "com.serilum.treeharvester_common_neoforge.events.LeafEvents"}, remap = false)
public class LeafEventsMixin {
    @WrapOperation(require = 0, method = "onWorldTick", at = {
            @At(value = "INVOKE", target = "Lcom/natamus/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"),
            @At(value = "INVOKE", target = "Lcom/serilum/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V")
    })
    private static void wrapDrop(Level level, BlockPos pos, Operation<Void> original) {
        handle(level, pos, () -> original.call(level, pos));
    }

    // TreeHarvester 10.3 drops decaying leaves through a dropBlock that also takes an entity and a
    // tool; 9.x used the 2-argument one above. Only one exists in any given version.
    @WrapOperation(require = 0, method = "onWorldTick", at = {
            @At(value = "INVOKE", target = "Lcom/natamus/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V"),
            @At(value = "INVOKE", target = "Lcom/serilum/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V")
    })
    private static void wrapDropWithEntity(Level level, BlockPos pos, Entity entity, ItemStack tool, Operation<Void> original) {
        handle(level, pos, () -> original.call(level, pos, entity, tool));
    }

    // TreeHarvester 11 decays most leaves through its own helper instead of calling randomTick here.
    @WrapOperation(require = 0, method = "onWorldTick", at = @At(value = "INVOKE", target = "Lcom/serilum/treeharvester_common_neoforge/util/Util;decayLeaf(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private static void wrapDecay(ServerLevel world, BlockPos pos, BlockState state, Operation<Void> original) {
        handle(world, pos, () -> original.call(world, pos, state));
    }

    @WrapOperation(method = "onWorldTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;randomTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private static void wrapRandom(BlockState instance, ServerLevel world, BlockPos pos, RandomSource random, Operation<Void> original) {
        handle(world, pos, () -> original.call(instance, world, pos, random));
    }

    private static void handle(Level world, BlockPos pos, Runnable action) {
        UUID owner = LeafOwners.TREE_HARVESTER.peek(pos);
        if (owner != null && world.getServer() != null) {
            Player p = world.getServer().getPlayerList().getPlayer(owner);
            if (p != null) {

                // This keeps the player's session alive in AutoPickupSessions.
                // As long as leaves are falling, the session will not time out.
                AutoPickupSessions.begin(p);

                AutoPickupApi.setBlockBreaker(p);
                AutoPickupSessions.beginDropContext(p, pos);

                try {
                    action.run();
                } finally {
                    AutoPickupSessions.endDropContext(p);
                    AutoPickupApi.clearBlockBreaker();
                }
                return;
            }
        }
        action.run();
    }
}