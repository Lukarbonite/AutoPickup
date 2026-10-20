package com.lukarbonite.autopickup.mixin;

import com.lukarbonite.autopickup.ItemSpawnHook;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    /**
     * Injects into the spawnEntity method to intercept item drops.
     * This is used for compatibility with mods like Tree Harvester that spawn
     * their item drops directly without using Block.dropStacks.
     */
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void autopickup_interceptItemSpawns(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (ItemSpawnHook.beforeSpawn((ServerLevel) (Object) this, entity)) {
            // Picked up whole: the item never enters the world.
            cir.setReturnValue(Boolean.TRUE);
        }
    }

    @Inject(method = "addFreshEntity", at = @At("TAIL"))
    private void autopickup_cleanupDelayedSpawns(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ItemSpawnHook.afterSpawn(entity);
    }
}
