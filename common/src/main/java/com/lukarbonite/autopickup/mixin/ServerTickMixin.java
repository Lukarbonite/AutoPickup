package com.lukarbonite.autopickup.mixin;

import com.lukarbonite.autopickup.compat.LeafOwners;
import com.lukarbonite.autopickup.AutoPickupApi;
import com.lukarbonite.autopickup.ExperienceCache;
import com.lukarbonite.autopickup.AutoPickupSessions;
import com.lukarbonite.autopickup.MobDeathDrops;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(MinecraftServer.class)
public class ServerTickMixin {

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void onServerTickEnd(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        // Process the experience cache at the end of the tick.
        ExperienceCache.onServerTick((MinecraftServer) (Object) this);

        // Age and prune per-player mining sessions.
        AutoPickupSessions.onServerTickEnd();

        // Close leftover mob-death scopes and age out tracked corpses.
        MobDeathDrops.onServerTickEnd();

        // Age and prune the tree mods' leaf owners.
        LeafOwners.onServerTickEnd();

        // Drop any compat block-breaker scope still open (a throw skipped its clear), so it can
        // never credit the next tick's drops to that player.
        AutoPickupApi.resetBlockBreakers();
    }
}