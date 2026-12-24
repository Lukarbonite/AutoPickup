package com.lukarbonite.autopickup.mixin;

import com.lukarbonite.autopickup.AutoPickupSessions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives a boat or minecart that a player breaks, and everything stored in it, to that player. */
@Mixin({EntityMinecart.class, EntityBoat.class})
public abstract class VehicleMixin {

    @Inject(method = "attackEntityFrom", at = @At("HEAD"))
    private void autopickup_openVehicleContext(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!(source.getTrueSource() instanceof EntityPlayerMP))
        {
            return;
        }
        AutoPickupSessions.openUseContext((EntityPlayerMP) source.getTrueSource(), new BlockPos((Entity) (Object) this));
    }

    // Every return, with the same check as above, so each open is matched by exactly one close.
    @Inject(method = "attackEntityFrom", at = @At("RETURN"))
    private void autopickup_closeVehicleContext(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!(source.getTrueSource() instanceof EntityPlayerMP))
        {
            return;
        }
        AutoPickupSessions.closeUseContext();
    }
}
