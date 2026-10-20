package com.onepunchcrafts.client.power;

import com.onepunchcrafts.common.entity.BorosEntity;
import com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;

/** Hostile hold pose overrides riding and technique animation without moving the camera. */
public final class BorosGrappleAnimation implements IAnimation {
    private final AbstractClientPlayer player;
    public BorosGrappleAnimation(AbstractClientPlayer player){this.player=player;}
    @Override public boolean isActive(){return player.getVehicle() instanceof BorosEntity b && b.holding(player);}
    @Override public void tick() {}
    @Override public void setupAnim(float delta) {}
    @Override public FirstPersonMode getFirstPersonMode(float delta){return FirstPersonMode.NONE;}
    @Override public Vec3f get3DTransform(String bone,TransformType type,float delta,Vec3f original) {
        if(type!=TransformType.ROTATION || !(player.getVehicle() instanceof BorosEntity b))return original;
        if(!java.util.Set.of("body","head","rightArm","leftArm","rightLeg","leftLeg").contains(bone))return original;
        if(player.swinging && ((player.swingingArm==net.minecraft.world.InteractionHand.OFF_HAND?"leftArm":"rightArm").equals(bone)))return original;
        double[] pose=BorosNpcGrappleRules.victimRotation(bone,b.actionAge(delta));
        return new Vec3f((float)pose[0],(float)pose[1],(float)pose[2]);
    }
}
