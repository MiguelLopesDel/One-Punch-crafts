package com.onepunchcrafts.client.power;

import com.onepunchcrafts.client.render.BorosThrowRenderer;
import com.onepunchcrafts.runtime.combat.BorosThrowRules;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;

/** Detached airborne recoil, with freely controlled camera and no sitting pose. */
public final class BorosThrownAnimation implements IAnimation {
    private final AbstractClientPlayer player;
    public BorosThrownAnimation(AbstractClientPlayer player){this.player=player;}
    @Override public boolean isActive(){return !player.isPassenger() && BorosThrowRenderer.flight(player.getId())!=null;}
    @Override public void tick() {}
    @Override public void setupAnim(float partial) {}
    @Override public FirstPersonMode getFirstPersonMode(float partial){return FirstPersonMode.NONE;}
    @Override public Vec3f get3DTransform(String bone,TransformType type,float partial,Vec3f original) {
        var flight=BorosThrowRenderer.flight(player.getId());
        if(type!=TransformType.ROTATION || flight==null || !java.util.Set.of("body","head","rightArm","leftArm","rightLeg","leftLeg").contains(bone))return original;
        double[] pose=BorosThrowRules.rotation(bone,flight.age(partial));
        if(bone.equals("body")) {
            double facing=Math.toDegrees(Math.atan2(-flight.launch().x,flight.launch().z))+180;
            pose[1]=Math.toRadians(net.minecraft.util.Mth.wrapDegrees((float)facing-player.yBodyRot));
        }
        return new Vec3f((float)pose[0],(float)pose[1],(float)pose[2]);
    }
}
