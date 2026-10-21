package com.onepunchcrafts.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.onepunchcrafts.common.entity.BorosEntity;
import com.onepunchcrafts.runtime.combat.BorosNpcPose;
import com.onepunchcrafts.runtime.combat.BorosNpcPose.Bone;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Standard slim skin UVs with authored armor and tapered hair, all driven by the server action beat. */
public final class BorosNpcModel extends EntityModel<BorosEntity> {
    private record Part(BorosNpcGeometry.Box box,ModelPart mesh) {}
    private final List<List<Part>> forms=new ArrayList<>();
    private Map<Bone,BorosNpcPose.Angles> pose=BorosNpcPose.sample(com.onepunchcrafts.runtime.combat.BorosNpcRules.Action.IDLE,0,0,0,0,0);
    private BorosEntity owner;
    private float tearAge=-1;
    private static final ResourceLocation WHITE=new ResourceLocation("minecraft","textures/block/white_concrete.png");
    public BorosNpcModel() {
        for(int form=0;form<3;form++) {
            var boxes=BorosNpcGeometry.boxes(form);MeshDefinition mesh=new MeshDefinition();
            for(int i=0;i<boxes.size();i++) {
                var b=boxes.get(i);
                mesh.getRoot().addOrReplaceChild("box"+i,CubeListBuilder.create().texOffs(b.u(),b.v())
                        .addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),new CubeDeformation(b.inflation())),PartPose.ZERO);
            }
            ModelPart root=LayerDefinition.create(mesh,64,64).bakeRoot();List<Part> parts=new ArrayList<>();
            for(int i=0;i<boxes.size();i++)parts.add(new Part(boxes.get(i),root.getChild("box"+i)));
            forms.add(List.copyOf(parts));
        }
    }
    @Override public void setupAnim(BorosEntity entity,float walk,float amount,float age,float headYaw,float headPitch) {
        owner=entity;float partial=Math.max(0,Math.min(1,age-entity.tickCount));
        tearAge=entity.tearAge(partial);
        float weight=BorosNpcTear.poseWeight(tearAge);
        if(weight<1) {
            var eased=new java.util.EnumMap<Bone,BorosNpcPose.Angles>(Bone.class);
            pose.forEach((bone,a)->eased.put(bone,new BorosNpcPose.Angles(a.x()*weight,a.y()*weight,a.z()*weight)));
            pose=eased;
        }
        pose=BorosNpcPose.sample(entity.action(),entity.actionAge(partial),entity.form(),
                (float)entity.getDeltaMovement().length(),age,headPitch);
    }
    /** Torn apart and re-forming: moves the piece resting at `center`; false while it is gone. */
    private boolean tear(PoseStack stack,BorosNpcGeometry.Point center,int index) {
        if(!BorosNpcTear.active(tearAge))return true;
        var t=BorosNpcTear.at(tearAge,center,index);
        if(!t.visible())return false;
        stack.translate((center.x()+t.dx())/16,(center.y()+t.dy())/16,(center.z()+t.dz())/16);
        stack.mulPose(Axis.XP.rotationDegrees(t.spinX()));stack.mulPose(Axis.ZP.rotationDegrees(t.spinZ()));
        stack.scale(t.scale(),t.scale(),t.scale());
        stack.translate(-center.x()/16,-center.y()/16,-center.z()/16);
        return true;
    }
    private void angles(PoseStack stack,BorosNpcPose.Angles angles) {
        stack.mulPose(Axis.ZP.rotationDegrees(angles.z()));
        stack.mulPose(Axis.YP.rotationDegrees(angles.y()));
        stack.mulPose(Axis.XP.rotationDegrees(angles.x()));
    }
    private void bone(PoseStack stack,Bone bone) {
        var root=BorosNpcGeometry.pivot(Bone.ROOT);
        stack.translate(root.x()/16,root.y()/16,root.z()/16);angles(stack,pose.get(Bone.ROOT));
        stack.translate(-root.x()/16,-root.y()/16,-root.z()/16);
        boolean shin=bone==Bone.RIGHT_SHIN || bone==Bone.LEFT_SHIN;
        if(bone!=Bone.BODY && bone!=Bone.RIGHT_LEG && bone!=Bone.LEFT_LEG && !shin)angles(stack,pose.get(Bone.BODY));
        boolean forearm=bone==Bone.RIGHT_FOREARM || bone==Bone.LEFT_FOREARM;
        if(shin || forearm) {
            Bone parent=shin?(bone==Bone.RIGHT_SHIN?Bone.RIGHT_LEG:Bone.LEFT_LEG)
                    :(bone==Bone.RIGHT_FOREARM?Bone.RIGHT_ARM:Bone.LEFT_ARM);
            var hip=BorosNpcGeometry.pivot(parent);
            stack.translate(hip.x()/16,hip.y()/16,hip.z()/16);angles(stack,pose.get(parent));
        }
        var pivot=BorosNpcGeometry.pivot(bone);
        stack.translate(pivot.x()/16,pivot.y()/16,pivot.z()/16);angles(stack,pose.get(bone));
    }
    @Override public void renderToBuffer(PoseStack stack,VertexConsumer vertices,int light,int overlay,float red,float green,float blue,float alpha) {
        int form=owner==null?0:owner.form();List<Part> parts=forms.get(form);
        for(int i=0;i<parts.size();i++) {
            Part part=parts.get(i);if(part.box.material()!=BorosNpcGeometry.Material.SKIN)continue;
            stack.pushPose();
            if(tear(stack,BorosNpcTear.center(part.box),i)) {
                bone(stack,part.box.bone());part.mesh.render(stack,vertices,light,overlay,red,green,blue,alpha);
            }
            stack.popPose();
        }
    }
    public void details(PoseStack stack,MultiBufferSource buffers,int light,int overlay) {
        if(owner==null)return;
        int form=owner.form();VertexConsumer vertices=buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        List<Part> parts=forms.get(form);
        for(int i=0;i<parts.size();i++) {
            Part part=parts.get(i);if(part.box.material()==BorosNpcGeometry.Material.SKIN)continue;
            stack.pushPose();
            if(!tear(stack,BorosNpcTear.center(part.box),i)){stack.popPose();continue;}
            bone(stack,part.box.bone());
            if(part.box.material()==BorosNpcGeometry.Material.CAPE && part.box.z()>0)
                stack.mulPose(Axis.XP.rotationDegrees(-5-(float)Math.sin(owner.tickCount*.13+part.box.y()*.2)*3));
            float[] color=BorosNpcGeometry.color(part.box.material(),form);
            part.mesh.render(stack,vertices,light,overlay,color[0],color[1],color[2],1);stack.popPose();
        }
        float eyeScale=BorosNpcTear.eyeScale(tearAge);var eyeCenter=BorosNpcTear.EYE;
        for(var eye:BorosNpcGeometry.eyes()) {
            stack.pushPose();
            if(eyeScale!=1) {
                // The eye he re-forms from stays put, swelling and glowing while the body is gone.
                stack.translate(eyeCenter.x()/16,eyeCenter.y()/16,eyeCenter.z()/16);stack.scale(eyeScale,eyeScale,eyeScale);
                stack.translate(-eyeCenter.x()/16,-eyeCenter.y()/16,-eyeCenter.z()/16);
            }
            bone(stack,Bone.HEAD);float[] color=BorosNpcGeometry.color(eye.material(),form);
            for(var face:BorosNpcGeometry.faces(eye)) for(var point:face)
                vertices.vertex(stack.last().pose(),point.x()/16,point.y()/16,point.z()/16)
                        .color(color[0],color[1],color[2],1).uv(.5f,.5f).overlayCoords(overlay).uv2(0xF000F0)
                        .normal(stack.last().normal(),0,0,-1).endVertex();
            stack.popPose();
        }
        var spikes=BorosNpcGeometry.spikes(form);
        for(int k=0;k<spikes.size();k++) {
            var spike=spikes.get(k);
            stack.pushPose();
            if(!tear(stack,BorosNpcTear.center(spike),parts.size()+k)){stack.popPose();continue;}
            bone(stack,spike.bone());float[] color=BorosNpcGeometry.color(spike.material(),form);
            for(var face:BorosNpcGeometry.faces(spike)) {
                Vector3f a=new Vector3f(face[1].x()-face[0].x(),face[1].y()-face[0].y(),face[1].z()-face[0].z());
                Vector3f b=new Vector3f(face[2].x()-face[0].x(),face[2].y()-face[0].y(),face[2].z()-face[0].z());
                Vector3f normal=a.cross(b).normalize();
                for(var point:face)vertices.vertex(stack.last().pose(),point.x()/16,point.y()/16,point.z()/16)
                        .color(color[0],color[1],color[2],1).uv(.5f,.5f).overlayCoords(overlay).uv2(light)
                        .normal(stack.last().normal(),normal.x,normal.y,normal.z).endVertex();
            }
            stack.popPose();
        }
    }
}
