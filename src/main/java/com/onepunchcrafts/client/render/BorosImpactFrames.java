package com.onepunchcrafts.client.render;

import com.onepunchcrafts.common.entity.BorosEntity;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Brief localized contrast beats; never pauses simulation or changes the player's camera. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT)
public final class BorosImpactFrames {
    private static final ManagedPostChain CHAIN=new ManagedPostChain(
            new net.minecraft.resources.ResourceLocation("onepunchcrafts","shaders/post/boros_impact.json"),"Boros martial impact");
    private static long started;
    private static float intensity=1;
    private static net.minecraft.world.phys.Vec3 contact;
    private static boolean escapeHeld,firstPersonHit;
    private BorosImpactFrames() {}
    public static void trigger(BorosEntity source) {
        var player=Minecraft.getInstance().player;
        if(player!=null && player.getId()==source.impactTarget())strike(.45f,source.position().add(0,1.4,0),Minecraft.getInstance().options.getCameraType().isFirstPerson());
    }
    public static void strike(float strength,net.minecraft.world.phys.Vec3 point,boolean receivingHit) {
        firstPersonHit=receivingHit;
        contact=point;
        intensity=Math.max(0,Math.min(1,strength));started=System.nanoTime();
    }
    @SubscribeEvent public static void input(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
        if(event.getEntity().getVehicle() instanceof BorosEntity boros && boros.holding(event.getEntity())) {
            boolean combo=event.getInput().shiftKeyDown && event.getInput().jumping;
            if(combo && !escapeHeld)com.onepunchcrafts.network.NetworkRegister.sendToServer(
                    new com.onepunchcrafts.network.packet.BorosGrappleEscapePacket());
            escapeHeld=combo;
            event.getInput().shiftKeyDown=false;
        } else escapeHeld=false;
    }
    @SubscribeEvent public static void world(net.minecraftforge.client.event.RenderLevelStageEvent event) {
        if(event.getStage()!=net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || started==0 || !CHAIN.isActive())return;
        double elapsed=(System.nanoTime()-started)/1_000_000.0;
        double duration=com.onepunchcrafts.runtime.combat.BorosStrikeMesh.frameDuration(intensity);
        if(elapsed>duration || contact==null)return;
        var cam=event.getCamera().getPosition();var relative=contact.subtract(cam);
        var clip=new org.joml.Vector4f((float)relative.x,(float)relative.y,(float)relative.z,1)
                .mul(event.getPoseStack().last().pose()).mul(event.getProjectionMatrix());
        if(!firstPersonHit && clip.w<=.001)return;
        // A hit on one's own torso is usually below/behind the first-person near plane.
        float x=firstPersonHit?.5f:clip.x/clip.w*.5f+.5f,y=firstPersonHit?.5f:clip.y/clip.w*.5f+.5f;
        if(x<0 || x>1 || y<0 || y>1)return;
        boolean reduced=com.onepunchcrafts.client.ClientConfig.CSRC_REDUCED_FLASHES.get();
        CHAIN.process(event.getPartialTick(),effect->{
            ManagedPostChain.setVec2(effect,"FocusPoint",x,y);
            ManagedPostChain.setFloat(effect,"Strength",intensity*(reduced?.2f:1));
            ManagedPostChain.setFloat(effect,"Progress",(float)(elapsed/duration));
            ManagedPostChain.setFloat(effect,"HitMark",firstPersonHit?(reduced?.2f:1):0);
        });
    }
}
