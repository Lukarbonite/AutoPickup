package com.lukarbonite.autopickup.mixin.compat.treeharvester;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import com.lukarbonite.autopickup.compat.LeafOwners;
import com.lukarbonite.autopickup.AutoPickupApi;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CopyOnWriteArrayList;

// One mixin for both TreeHarvester packages (it moved from com.natamus to com.serilum in 9.5).
// @Pseudo: only the installed one exists; the mixin plugin also skips the other by name.
@Pseudo
@Mixin(targets = {"com.natamus.treeharvester_common_neoforge.processing.LeafProcessing", "com.serilum.treeharvester_common_neoforge.processing.LeafProcessing"}, remap = false)
public class LeafProcessingMixin {

    // TreeHarvester 11 queues leaves in queueLeafBreak; older versions do it in breakTreeLeaves.
    @WrapOperation(method = {"breakTreeLeaves", "queueLeafBreak"},
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CopyOnWriteArrayList;add(Ljava/lang/Object;)Z"),
            remap = false)
    private static boolean tagLeaf(CopyOnWriteArrayList instance, Object element, Operation<Boolean> original) {
        // Note the leaf's owner beside TreeHarvester's list (not in it), for LeafEventsMixin to credit its decay.
        Player breaker = AutoPickupApi.getBlockBreaker();
        if (element instanceof BlockPos && breaker != null) {
            LeafOwners.TREE_HARVESTER.track((BlockPos) element, breaker.getUUID());
        }
        return original.call(instance, element);
    }
}
