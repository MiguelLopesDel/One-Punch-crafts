package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.network.TickablePacketListener;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MixinServerGamePacketListenerImpl implements ServerPlayerConnection, TickablePacketListener, ServerGamePacketListener {

    @Inject(method="teleport(DDDFFLjava/util/Set;)V",at=@At("HEAD"))
    private void onepunchcrafts$cancelDashOnCorrection(double x,double y,double z,float yaw,float pitch,
            java.util.Set<net.minecraft.world.entity.RelativeMovement> relative,CallbackInfo ci) {
        com.onepunchcrafts.minecraft.GarouCombatSystem.positionCorrected(player);
        if(HelpUtility.getSkillData(player).getSkillPack() instanceof com.onepunchcrafts.common.skills.boros.BorosPack boros)
            boros.stopPropulsion();
    }

    @Shadow
    public ServerPlayer player;

    @Shadow
    private boolean clientIsFloating;

    @Shadow
    public abstract boolean isPlayerCollidingWithAnythingNew(LevelReader pLevel, AABB pBox, double pX, double pY, double pZ);

    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;clientIsFloating:Z"))
    public void tick(CallbackInfo ci) {
        if (HelpUtility.hasSaitamaPowerSet(this.player)
                || com.onepunchcrafts.minecraft.GarouCombatSystem.controlsFlight(this.player)
                || com.onepunchcrafts.minecraft.BorosFlightTrail.active(this.player)
                || com.onepunchcrafts.minecraft.BorosThrowSystem.active(this.player)) this.clientIsFloating = false;
        else HelpUtility.getSaitamaPack(this.player).ifPresent(sai -> this.clientIsFloating = false);
    }

    @Redirect(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isChangingDimension()Z", ordinal = 0))
    public boolean isChangingDimension(ServerPlayer player) {
        if (HelpUtility.hasSaitamaPowerSet(this.player) || com.onepunchcrafts.minecraft.BorosThrowSystem.active(player)) return true;
        return HelpUtility.getSaitamaPack(this.player)
                .map(p -> true)
                .orElseGet(player::isChangingDimension);
    }

}
