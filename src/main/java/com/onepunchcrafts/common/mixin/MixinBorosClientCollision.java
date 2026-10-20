package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.client.power.BorosFlightClient;
import com.onepunchcrafts.minecraft.GarouFlightCollision;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Do not re-clip an already swept diagonal as one large axis-separated step. */
@Mixin(Entity.class)
public abstract class MixinBorosClientCollision {
    @Inject(method = "collide", at = @At("HEAD"), cancellable = true)
    private void onepunchcrafts$sweepLocalFlight(Vec3 motion, CallbackInfoReturnable<Vec3> ci) {
        if ((Object)this instanceof LocalPlayer player && BorosFlightClient.processingMove(player)) {
            Vec3 prepared = BorosFlightClient.preparedMove(player);
            ci.setReturnValue(prepared.subtract(motion).lengthSqr() < 1e-12
                    ? motion : GarouFlightCollision.clip(player, motion, false));
        }
    }
}
