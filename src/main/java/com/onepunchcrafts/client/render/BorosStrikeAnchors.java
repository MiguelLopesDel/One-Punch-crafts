package com.onepunchcrafts.client.render;

import com.onepunchcrafts.client.model.BorosNpcGeometry;
import com.onepunchcrafts.runtime.combat.*;
import com.onepunchcrafts.runtime.combat.BorosNpcPose.Bone;
import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;

/** Applies the production model hierarchy to the striking hand or foot. */
public final class BorosStrikeAnchors {
    private static V rotate(V p,BorosNpcPose.Angles a) {
        double x=Math.toRadians(a.x()),y=Math.toRadians(a.y()),z=Math.toRadians(a.z());
        p=new V(p.x(),p.y()*Math.cos(x)-p.z()*Math.sin(x),p.y()*Math.sin(x)+p.z()*Math.cos(x));
        p=new V(p.x()*Math.cos(y)+p.z()*Math.sin(y),p.y(),-p.x()*Math.sin(y)+p.z()*Math.cos(y));
        return new V(p.x()*Math.cos(z)-p.y()*Math.sin(z),p.x()*Math.sin(z)+p.y()*Math.cos(z),p.z());
    }
    private static V pivot(Bone bone){var p=BorosNpcGeometry.pivot(bone);return new V(p.x()/16.,p.y()/16.,p.z()/16.);}
    public static V sample(BorosNpcRules.Action action,float age,int form,boolean left,float pitch) {
        var pose=BorosNpcPose.sample(action,age,form,0,age,pitch);
        boolean kick=action==BorosNpcRules.Action.AERIAL_KNEE || action==BorosNpcRules.Action.KICK || action==BorosNpcRules.Action.RUSH && age>=16;
        Bone parent=kick?(left?Bone.LEFT_LEG:Bone.RIGHT_LEG):(left?Bone.LEFT_ARM:Bone.RIGHT_ARM);
        Bone child=kick?(left?Bone.LEFT_SHIN:Bone.RIGHT_SHIN):(left?Bone.LEFT_FOREARM:Bone.RIGHT_FOREARM);
        V p=action==BorosNpcRules.Action.AERIAL_KNEE?pivot(child):rotate(new V(0,5.5/16.,0),pose.get(child)).add(pivot(child));
        p=rotate(p,pose.get(parent)).add(pivot(parent));
        if(!kick)p=rotate(p,pose.get(Bone.BODY));
        V root=pivot(Bone.ROOT);p=rotate(p.add(root.mul(-1)),pose.get(Bone.ROOT)).add(root);
        return new V(p.x(),1.5-p.y(),-p.z()).mul(BorosNpcGeometry.RENDER_SCALE);
    }
    private BorosStrikeAnchors() {}
}
