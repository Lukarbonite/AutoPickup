package com.lukarbonite.autopickup.mixin.compat.treeharvester;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lukarbonite.autopickup.AutoPickupApi;
import com.lukarbonite.autopickup.AutoPickupSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// One mixin for both TreeHarvester packages (it moved from com.natamus to com.serilum in 9.5).
// @Pseudo: only the installed one exists; the mixin plugin also skips the other by name.
@Pseudo
@Mixin(targets = {"com.natamus.treeharvester_common_neoforge.events.TreeCutEvents", "com.serilum.treeharvester_common_neoforge.events.TreeCutEvents"}, remap = false)
public class TreeCutEventsMixin {

    @Inject(method = "onTreeHarvest", at = @At("HEAD"), remap = false)
    private static void onHead(Level level, Player player, BlockPos bpos, BlockState state,
                                BlockEntity be, CallbackInfoReturnable<Boolean> cir) {
        AutoPickupApi.setBlockBreaker(player);
    }

    @Inject(method = "onTreeHarvest", at = @At("RETURN"), remap = false)
    private static void onReturn(Level level, Player player, BlockPos bpos, BlockState state,
                                  BlockEntity be, CallbackInfoReturnable<Boolean> cir) {
        AutoPickupApi.clearBlockBreaker();
    }

    @WrapOperation(require = 0, method = "onTreeHarvest",
            at = {@At(value = "INVOKE",
                    target = "Lcom/natamus/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"),
                    @At(value = "INVOKE",
                    target = "Lcom/serilum/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V")},
            remap = false)
    private static void wrapLogDrop(Level world, BlockPos pos, Operation<Void> original) {
        Player player = AutoPickupApi.getBlockBreaker();
        if (player != null) {
            AutoPickupSessions.begin(player);
            AutoPickupSessions.addBreak(player, pos);
            AutoPickupSessions.beginDropContext(player, pos);
            try {
                original.call(world, pos);
            } finally {
                AutoPickupSessions.endDropContext(player);
            }
        } else {
            original.call(world, pos);
        }
    }

    // TreeHarvester 10.x drops each log through a dropBlock that also takes the player and their
    // tool: from onTreeHarvest itself in 10.0 and 10.1, from harvestTree (called by onTreeHarvest)
    // since 10.2. 9.x used the 2-argument one above. Each version has exactly one of these calls,
    // hence require = 0 on both wrappers.
    @WrapOperation(require = 0, method = {"onTreeHarvest", "harvestTree"}, at = {
            @At(value = "INVOKE", target = "Lcom/natamus/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V"),
            @At(value = "INVOKE", target = "Lcom/serilum/collective_common_neoforge/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V")
    })
    private static void wrapLogDropWithBreaker(Level world, BlockPos pos, Entity breaker, ItemStack tool, Operation<Void> original) {
        Player player = breaker instanceof Player ? (Player) breaker : AutoPickupApi.getBlockBreaker();
        if (player != null) {
            AutoPickupSessions.begin(player);
            AutoPickupSessions.addBreak(player, pos);
            AutoPickupSessions.beginDropContext(player, pos);
            try {
                original.call(world, pos, breaker, tool);
            } finally {
                AutoPickupSessions.endDropContext(player);
            }
        } else {
            original.call(world, pos, breaker, tool);
        }
    }
}
