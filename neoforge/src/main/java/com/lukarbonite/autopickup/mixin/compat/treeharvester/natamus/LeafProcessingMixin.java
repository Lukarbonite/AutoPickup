package com.lukarbonite.autopickup.mixin.compat.treeharvester.natamus;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import com.lukarbonite.autopickup.compat.LeafOwners;
import com.lukarbonite.autopickup.AutoPickupApi;
import com.natamus.treeharvester_common_neoforge.processing.LeafProcessing;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CopyOnWriteArrayList;

@Mixin(value = LeafProcessing.class, remap = false)
public class LeafProcessingMixin {
    @WrapOperation(method = "breakTreeLeaves", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CopyOnWriteArrayList;add(Ljava/lang/Object;)Z"))
    private static boolean tagLeaf(CopyOnWriteArrayList instance, Object element, Operation<Boolean> original) {
        // Note the leaf's owner beside TreeHarvester's list (not in it), for LeafEventsMixin to credit its decay.
        Player breaker = AutoPickupApi.getBlockBreaker();
        if (element instanceof BlockPos && breaker != null) {
            LeafOwners.TREE_HARVESTER.track((BlockPos) element, breaker.getUUID());
        }
        return original.call(instance, element);
    }
}