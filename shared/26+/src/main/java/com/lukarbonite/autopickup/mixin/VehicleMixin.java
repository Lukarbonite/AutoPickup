package com.lukarbonite.autopickup.mixin;

import com.lukarbonite.autopickup.AutoPickupSessions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives a boat or minecart that a player breaks, and everything stored in it, to that player. */
@Mixin(VehicleEntity.class)
public abstract class VehicleMixin {

    @Inject(method = "hurtServer", at = @At("HEAD"))
    private void autopickup_openVehicleContext(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!(source.getEntity() instanceof ServerPlayer))
        {
            return;
        }
        AutoPickupSessions.openUseContext((ServerPlayer) source.getEntity(), ((Entity) (Object) this).blockPosition());
    }

    // Every return, with the same check as above, so each open is matched by exactly one close.
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void autopickup_closeVehicleContext(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!(source.getEntity() instanceof ServerPlayer))
        {
            return;
        }
        AutoPickupSessions.closeUseContext();
    }
}
