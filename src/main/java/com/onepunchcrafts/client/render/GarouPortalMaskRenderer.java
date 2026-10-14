package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/** Black alpha masks for Garou portals; the bright rim and gravity lines are drawn by GarouVfxRenderer. */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class GarouPortalMaskRenderer {
    private static final ResourceLocation VOID = new ResourceLocation("minecraft", "textures/environment/end_sky.png");

    private GarouPortalMaskRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var portals = GarouVfxRenderer.portalStates(event.getPartialTick());
        if (portals.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityTranslucent(VOID));
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = pose.last().pose();
        for (GarouVfxRenderer.PortalState portal : portals) renderMask(vertices, matrix, camera, portal);
        buffers.endBatch(RenderType.entityTranslucent(VOID));
        pose.popPose();
    }

    private static void renderMask(VertexConsumer vertices, Matrix4f matrix, Vec3 camera,
                                   GarouVfxRenderer.PortalState portal) {
        float life = Math.max(1, portal.lifeTicks());
        float fade = (float) Math.pow(1 - portal.age() / life, 1.4);
        float pulse = 1.0f + 0.05f * (float) Math.sin(portal.age() * 0.42f);
        float radius = portal.scale() * pulse * (portal.combo() ? 1.18f : 0.92f);
        Vec3 facing = camera.subtract(portal.origin());
        if (facing.lengthSqr() < 1.0e-4) facing = portal.direction();
        facing = facing.normalize();
        Vec3 right = facing.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0e-4) right = new Vec3(1, 0, 0);
        right = right.normalize().scale(radius);
        Vec3 up = right.cross(facing).normalize().scale(radius * 1.35f);

        Vec3 a = portal.origin().subtract(right).subtract(up);
        Vec3 b = portal.origin().add(right).subtract(up);
        Vec3 c = portal.origin().add(right).add(up);
        Vec3 d = portal.origin().subtract(right).add(up);
        float alpha = 0.82f * fade;
        vertex(vertices, matrix, a, 0, 1, alpha, facing);
        vertex(vertices, matrix, b, 1, 1, alpha, facing);
        vertex(vertices, matrix, c, 1, 0, alpha, facing);
        vertex(vertices, matrix, d, 0, 0, alpha, facing);
        // Back face keeps the disk absolute-black when viewed from behind.
        vertex(vertices, matrix, d, 0, 0, alpha, facing.scale(-1));
        vertex(vertices, matrix, c, 1, 0, alpha, facing.scale(-1));
        vertex(vertices, matrix, b, 1, 1, alpha, facing.scale(-1));
        vertex(vertices, matrix, a, 0, 1, alpha, facing.scale(-1));
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 point, float u, float v,
                               float alpha, Vec3 normal) {
        vertices.vertex(matrix, (float) point.x, (float) point.y, (float) point.z)
                .color(0.0f, 0.0f, 0.0f, alpha).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }
}
