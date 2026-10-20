package com.lukarbonite.autopickup.mixin.compat.treeharvester.natamus;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.UUID;
import com.lukarbonite.autopickup.compat.LeafOwners;
import com.lukarbonite.autopickup.AutoPickupApi;
import com.lukarbonite.autopickup.AutoPickupSessions;
import com.natamus.treeharvester_common_neoforge.events.LeafEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LeafEvents.class, remap = false)
public class LeafEventsMixin {
    @WrapOperation(method = "onWorldTick", at = {
            @At(value = "INVOKE", target = "Lcom/natamus/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"),
            @At(value = "INVOKE", target = "Lcom/serilum/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V")
    })
    private static void wrapDrop(Level level, BlockPos pos, Operation<Void> original) {
        handle(level, pos, () -> original.call(level, pos));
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