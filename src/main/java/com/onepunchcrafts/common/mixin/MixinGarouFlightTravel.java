package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.client.power.GarouCombatClient;
import com.onepunchcrafts.minecraft.GarouFlightCollision;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Local prediction owns flight physics; vanilla ground/creative drag must not apply a second time. */
@Mixin(Player.class)
public abstract class MixinGarouFlightTravel {
    @Inject(method="travel",at=@At("HEAD"),cancellable=true)
    private void onepunchcrafts$flightTravel(Vec3 input, CallbackInfo ci) {
        if (!((Object)this instanceof LocalPlayer player) || !GarouCombatClient.controlsTravel(player)) return;
        Vec3 motion=GarouFlightCollision.clip(player,player.getDeltaMovement());
        player.setDeltaMovement(motion);
        player.move(MoverType.SELF,motion);
        player.calculateEntityAnimation(false);
        ci.cancel();
    }
}
