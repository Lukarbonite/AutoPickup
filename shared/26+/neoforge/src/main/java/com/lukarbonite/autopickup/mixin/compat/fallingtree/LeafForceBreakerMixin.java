package com.lukarbonite.autopickup.mixin.compat.fallingtree;

import com.lukarbonite.autopickup.AutoPickupSessions;
import fr.rakambda.fallingtree.common.tree.Tree;
import fr.rakambda.fallingtree.common.tree.breaking.LeafForceBreaker;
import fr.rakambda.fallingtree.common.wrapper.ILevel;
import fr.rakambda.fallingtree.common.wrapper.IPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FallingTree's "force break decay leaves" breaks the felled tree's leaves itself. Marking the whole
 * call as the player's own break puts every drop it spawns on the player's break stack, where
 * ServerLevelMixin's on-stack fallback ({@code currentBreakOwner}) picks it up.
 *
 * <p>Hooks the public method rather than the lambda inside it that drops each leaf: the lambda's
 * synthetic name and parameters change between FallingTree builds, the public signature has not.
 * This credits slightly more than the leaf drops alone: any ownerless item spawned during the call,
 * such as something attached to a leaf that removing it knocks loose. That is still the player's
 * tree-breaking action, so it belongs to them.
 *
 * <p>If the call throws, RETURN is skipped; the end-of-tick safety net in SessionTracker clears the
 * break stack, so the scope ends with that tick at the latest.
 */
@Mixin(value = LeafForceBreaker.class, remap = false)
public class LeafForceBreakerMixin {

    @Inject(method = "forceBreakDecayLeaves", at = @At("HEAD"), remap = false)
    private void autopickup_enterLeafBreak(IPlayer iPlayer, Tree tree, ILevel level, CallbackInfo ci) {
        Object raw = iPlayer.getRaw();
        // Entered unconditionally (null is allowed) so it always pairs with the exit at RETURN.
        AutoPickupSessions.enterPlayerBreak(raw instanceof Player ? (Player) raw : null);
    }

    @Inject(method = "forceBreakDecayLeaves", at = @At("RETURN"), remap = false)
    private void autopickup_exitLeafBreak(IPlayer iPlayer, Tree tree, ILevel level, CallbackInfo ci) {
        AutoPickupSessions.exitPlayerBreak();
    }
}
