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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

// TreeHarvester 11 moved harvestTree here from TreeCutEvents, whose mixin still sets the breaker.
@Pseudo
@Mixin(targets = "com.serilum.treeharvester_common_fabric.processing.TreeProcessing", remap = false)
public class TreeProcessingMixin {
    @WrapOperation(require = 0, method = "harvestTree", at = {
            @At(value = "INVOKE", target = "Lcom/natamus/collective_common_fabric/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V"),
            @At(value = "INVOKE", target = "Lcom/serilum/collective_common_fabric/functions/BlockFunctions;dropBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V")
    }, remap = true)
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
