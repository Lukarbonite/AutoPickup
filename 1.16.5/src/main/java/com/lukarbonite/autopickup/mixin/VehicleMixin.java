package com.lukarbonite.autopickup.mixin;

import com.lukarbonite.autopickup.AutoPickupSessions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives a boat or minecart that a player breaks, and everything stored in it, to that player. */
@Mixin({AbstractMinecart.class, Boat.class})
public abstract class VehicleMixin {

    @Inject(method = "hurt", at = @At("HEAD"))
    private void autopickup_openVehicleContext(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!(source.getEntity() instanceof ServerPlayer))
        {
            return;
        }
        AutoPickupSessions.openUseContext((ServerPlayer) source.getEntity(), ((Entity) (Object) this).blockPosition());
    }

    // Every return, with the same check as above, so each open is matched by exactly one close.
    @Inject(method = "hurt", at = @At("RETURN"))
    private void autopickup_closeVehicleContext(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!(source.getEntity() instanceof ServerPlayer))
        {
            return;
        }
        AutoPickupSessions.closeUseContext();
    }
}
