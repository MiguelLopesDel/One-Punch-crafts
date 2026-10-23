package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;

/**
 * The orbit dimension's sky (orbit_sky.fsh): the planet seen from the height of the orbit throw's arc, the
 * thinning air, the stars and the reentry fire, from the arc's clock in {@link OrbitClient}. No clouds, no
 * weather, no vanilla sun.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class OrbitSky extends DimensionSpecialEffects {
    private static ShaderInstance shader;
    private static VertexBuffer quad;

    private OrbitSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @SubscribeEvent
    public static void effects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(new ResourceLocation("onepunchcrafts", "orbit"), new OrbitSky());
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), new ResourceLocation("onepunchcrafts", "orbit_sky"),
                DefaultVertexFormat.POSITION), loaded -> shader = loaded);
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera,
                             Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        if (shader == null) return false;
        double tick = OrbitClient.tick(partialTick);
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("Altitude").set((float) com.onepunchcrafts.runtime.combat.OrbitTableFlip.altitude(tick));
        shader.safeGetUniform("Space").set((float) com.onepunchcrafts.runtime.combat.OrbitTableFlip.space(tick));
        shader.safeGetUniform("Heat").set((float) com.onepunchcrafts.runtime.combat.OrbitTableFlip.heat(tick));
        shader.safeGetUniform("Clock").set((float) (tick / 20));
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        if (quad == null) {
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            builder.vertex(-1, -1, 0).endVertex();
            builder.vertex(1, -1, 0).endVertex();
            builder.vertex(1, 1, 0).endVertex();
            builder.vertex(-1, 1, 0).endVertex();
            quad = new VertexBuffer(VertexBuffer.Usage.STATIC);
            quad.bind();
            quad.upload(builder.end());
        } else quad.bind();
        // the camera's rotation only: the quad already covers the screen
        quad.drawWithShader(poseStack.last().pose(), projectionMatrix, shader);
        VertexBuffer.unbind();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        return true;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, double camX, double camY,
                                double camZ, Matrix4f projectionMatrix) { return true; }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture, double camX,
                                     double camY, double camZ) { return true; }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) { return true; }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) { return OrbitClient.fogColor(); }

    @Override
    public boolean isFoggyAt(int x, int z) { return false; }
}
