package com.onepunchcrafts.client.power;

import com.onepunchcrafts.client.render.BorosFlightVfxRenderer;
import com.onepunchcrafts.runtime.combat.BorosFlightPose;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

/** A lower-priority locomotion layer; technique animations keep their own layer. */
public final class BorosFlightAnimation implements IAnimation {
    private static final java.util.Set<String> BONES=java.util.Set.of("body","head","torso","rightArm","leftArm","rightLeg","leftLeg");
    private final AbstractClientPlayer player;
    private float blend,previousBlend,speed,previousSpeed,bank,previousBank,lastYaw;
    public BorosFlightAnimation(AbstractClientPlayer player){this.player=player;lastYaw=player.getYRot();}
    @Override public void tick() {
        var flight=BorosFlightVfxRenderer.flight(player.getId());
        previousBlend=blend;previousSpeed=speed;previousBank=bank;
        blend+=((flight==null?0:1)-blend)*.3f;
        speed+=((flight==null?0:flight.speed())-speed)*.35f;
        float turn=Mth.wrapDegrees(player.getYRot()-lastYaw);lastYaw=player.getYRot();
        bank+=(Mth.clamp(-turn*2,-28,28)-bank)*.25f;
    }
    @Override public boolean isActive(){return blend>.002f || BorosFlightVfxRenderer.flight(player.getId())!=null;}
    @Override public void setupAnim(float tickDelta) {}
    @Override public FirstPersonMode getFirstPersonMode(float delta){return FirstPersonMode.NONE;}
    @Override public Vec3f get3DTransform(String bone,TransformType type,float delta,Vec3f original) {
        if(type!=TransformType.ROTATION)return original;
        if(!BONES.contains(bone))return original;
        float weight=Mth.lerp(delta,previousBlend,blend),velocity=Mth.lerp(delta,previousSpeed,speed);
        double[] pose=BorosFlightPose.rotation(bone,velocity,player.getXRot(),
                Mth.lerp(delta,previousBank,bank),player.tickCount+delta);
        return new Vec3f(Mth.lerp(weight,original.getX(),(float)pose[0]),
                Mth.lerp(weight,original.getY(),(float)pose[1]),Mth.lerp(weight,original.getZ(),(float)pose[2]));
    }
}
