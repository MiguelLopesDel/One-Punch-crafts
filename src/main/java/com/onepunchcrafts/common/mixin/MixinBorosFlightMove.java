package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.common.skills.boros.BorosPack;
import com.onepunchcrafts.minecraft.BorosFlightTrail;
import com.onepunchcrafts.minecraft.GarouFlightCollision;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Match packet movement collision to the straight corridor prepared by powered flight. */
@Mixin(Entity.class)
public abstract class MixinBorosFlightMove {
    @Unique private boolean onepunchcrafts$borosMoving;

    @Inject(method = "move", at = @At("HEAD"))
    private void onepunchcrafts$prepareFlightMove(MoverType type, Vec3 motion, CallbackInfo ci) {
        onepunchcrafts$borosMoving = false;
        if (!((Object)this instanceof ServerPlayer player) || !BorosFlightTrail.active(player)
                || type != MoverType.PLAYER && type != MoverType.SELF) return;
        onepunchcrafts$borosMoving = true;
        player.fallDistance = 0;
        if (HelpUtility.getSkillData(player).getSkillPack() instanceof BorosPack pack && pack.isDestructiveMode())
            BorosFlightTrail.clearPath(player, motion, pack.getCurrentForm());
    }

    @Inject(method = "collide", at = @At("HEAD"), cancellable = true)
    private void onepunchcrafts$sweepFlightCollision(Vec3 motion, CallbackInfoReturnable<Vec3> ci) {
        if (onepunchcrafts$borosMoving && (Object)this instanceof ServerPlayer player) {
            Vec3 allowed=GarouFlightCollision.clip(player, motion, false);
            BorosFlightTrail.waterContact(player, allowed);
            ci.setReturnValue(allowed);
        }
    }

    @Inject(method = "move", at = @At("RETURN"))
    private void onepunchcrafts$finishFlightMove(MoverType type, Vec3 motion, CallbackInfo ci) {
        onepunchcrafts$borosMoving = false;
    }
}
