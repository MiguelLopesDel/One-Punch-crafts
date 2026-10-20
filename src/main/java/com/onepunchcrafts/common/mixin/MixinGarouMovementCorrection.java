package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.client.power.GarouCombatClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs after vanilla applies the correction on the client main thread. */
@Mixin(ClientPacketListener.class)
public abstract class MixinGarouMovementCorrection {
    @Inject(method="handleSetEntityMotion",at=@At("HEAD"),cancellable=true)
    private void onePunchCrafts$borosFullPrecision(net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket packet,CallbackInfo ci) {
        var player=net.minecraft.client.Minecraft.getInstance().player;
        if(player!=null && packet.getId()==player.getId()
                && com.onepunchcrafts.client.power.BorosFlightClient.controls(player))ci.cancel();
    }

    @Inject(method="handleMovePlayer",at=@At("TAIL"))
    private void onepunchcrafts$cancelCorrectedDash(ClientboundPlayerPositionPacket packet,CallbackInfo ci) {
        GarouCombatClient.positionCorrected();
        com.onepunchcrafts.client.power.BorosFlightClient.corrected();
    }
}
