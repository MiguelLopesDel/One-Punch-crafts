package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.client.power.BorosFlightClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class MixinBorosFlightTravel {
    @Inject(method="travel",at=@At("HEAD"),cancellable=true)
    private void onePunchCrafts$borosTravel(Vec3 input,CallbackInfo ci) {
        if((Object)this instanceof LocalPlayer player && BorosFlightClient.controls(player)) {
            Vec3 velocity=BorosFlightClient.travel(player);
            player.setDeltaMovement(velocity);
            boolean previous = player.noPhysics;
            boolean passage = BorosFlightClient.confirmedPassage(player);
            BorosFlightClient.beginMove();
            try {
                // The server has already cleared and checked this exact segment.
                if (passage) player.noPhysics = true;
                player.move(MoverType.SELF,velocity);
                if (passage) {
                    // Entity.move's noPhysics branch does not refresh collision state.
                    player.horizontalCollision = false;
                    player.minorHorizontalCollision = false;
                    player.verticalCollision = false;
                    player.verticalCollisionBelow = false;
                    player.setOnGround(false);
                }
            } finally {
                player.noPhysics = previous;
                BorosFlightClient.endMove();
            }
            player.calculateEntityAnimation(false);ci.cancel();
        }
    }
}
