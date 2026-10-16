package com.onepunchcrafts.client.render;

import com.onepunchcrafts.network.packet.GarouVfxPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/**
 * Draws the Gravity Knuckle through {@code gravity_lens.json}: a post pass per field that bends the
 * finished picture around it (GravityLens holds its sizes and curves). The charge follows the caster's
 * fist every frame; the singularity stays where the punch landed; the collapse is a short burst there.
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class GravityWellRenderer {
    private static final ManagedPostChain CHAIN = new ManagedPostChain(
            new ResourceLocation(MODID, "shaders/post/gravity_lens.json"), "Gravity lens");
    private static final int MAX_DRAWN = 6;

    private enum Kind { CHARGE, WELL, COLLAPSE }

    private record Field(Kind kind, int caster, Vec3 centre, long start, int life, float seed, ClientLevel level, float scale) {}

    private static final List<Field> FIELDS = new ArrayList<>();

    private GravityWellRenderer() {}

    /** One of the styles GRAVITY_CHARGE, GRAVITY_WELL, GRAVITY_COLLAPSE. */
    public static void event(int caster, Vec3 origin, int style, int lifeTicks, float scale) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Kind kind = style == GarouVfxPacket.GRAVITY_CHARGE ? Kind.CHARGE
                : style == GarouVfxPacket.GRAVITY_WELL ? Kind.WELL : Kind.COLLAPSE;
        if (FIELDS.size() >= 32) FIELDS.remove(0);
        int life = kind == Kind.COLLAPSE ? GravityLens.FLASH_TICKS : Math.max(1, lifeTicks);
        float seed = (float) ((origin.x * 12.9898 + origin.z * 78.233 + level.getGameTime()) % 97.0);
        FIELDS.add(new Field(kind, caster, origin, level.getGameTime(), life, seed, level, scale));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ClientLevel level = Minecraft.getInstance().level;
        FIELDS.removeIf(f -> f.level != level || level == null || level.getGameTime() - f.start > f.life + 1);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || FIELDS.isEmpty() || !CHAIN.isActive()) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) return;
        float partial = event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
        Matrix4f view = ManagedPostChain.afterLevelViewRotation();
        Matrix4f invProjection = new Matrix4f(projection).invert();
        List<Field> drawn = FIELDS.stream().filter(f -> f.level == level)
                .sorted(Comparator.comparingDouble((Field f) -> centre(f, minecraft, partial).distanceToSqr(camera)))
                .limit(MAX_DRAWN).toList();
        if (drawn.isEmpty()) return;
        CHAIN.prepareTargets();
        var main = minecraft.getMainRenderTarget();
        var worldDepth = CHAIN.target("world_depth");
        if (worldDepth == null) return;
        if (main.isStencilEnabled() && !worldDepth.isStencilEnabled()) worldDepth.enableStencil();
        worldDepth.copyDepthFrom(main);
        try {
            for (Field field : drawn) {
                draw(field, minecraft, level, partial, camera, projection, view, invProjection);
                // the chain's last pass clears main's depth: every field must see the world's
                main.copyDepthFrom(worldDepth);
            }
        } finally {
            main.copyDepthFrom(worldDepth);
            main.bindWrite(false);
        }
    }

    /** Where a field is now: the caster's right fist for a charge, the landing point otherwise. */
    private static Vec3 centre(Field field, Minecraft minecraft, float partial) {
        if (field.kind != Kind.CHARGE || minecraft.level == null) return field.centre;
        Entity caster = minecraft.level.getEntity(field.caster);
        if (caster == null) return field.centre;
        Vec3 eye = caster.getEyePosition(partial);
        Vec3 look = caster.getViewVector(partial);
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look).normalize();
        return eye.add(look.scale(1.0)).add(side.scale(0.35)).add(up.scale(-0.3));
    }

    private static void draw(Field field, Minecraft minecraft, ClientLevel level, float partial, Vec3 camera,
                             Matrix4f projection, Matrix4f view, Matrix4f invProjection) {
        float age = level.getGameTime() - field.start + partial;
        boolean firstPerson = field.kind == Kind.CHARGE && minecraft.player != null
                && field.caster == minecraft.player.getId() && minecraft.options.getCameraType().isFirstPerson();
        float fieldBlocks, coreBlocks, strength, flash = 0;
        switch (field.kind) {
            case CHARGE -> {
                fieldBlocks = firstPerson ? GravityLens.CHARGE_FIRST_PERSON_FIELD : GravityLens.CHARGE_FIELD;
                coreBlocks = firstPerson ? GravityLens.CHARGE_FIRST_PERSON_CORE : GravityLens.CHARGE_CORE;
                strength = GravityLens.strength(age, field.life);
            }
            case WELL -> {
                // the packet's scale is the pull radius: a smaller well looks smaller
                float size = Math.max(0.2f, field.scale / 14f);
                fieldBlocks = GravityLens.WELL_FIELD * size;
                coreBlocks = GravityLens.WELL_CORE * size;
                strength = GravityLens.strength(age, field.life);
            }
            default -> {
                fieldBlocks = GravityLens.WELL_FIELD;
                coreBlocks = 0;
                strength = 0;
                flash = GravityLens.flash(age);
            }
        }
        if (strength <= 0.001f && flash <= 0.001f) return;
        Vec3 rel = centre(field, minecraft, partial).subtract(camera);
        Vector4f clip = new Matrix4f(projection).mul(view).transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1));
        if (clip.w <= 0.05f) return;
        float screenX = clip.x / clip.w * 0.5f + 0.5f, screenY = clip.y / clip.w * 0.5f + 0.5f;
        float distance = (float) rel.length();
        float focal = projection.m11();
        float fieldOnScreen = GravityLens.screenRadius(fieldBlocks, distance, focal);
        // wholly off screen: nothing to bend
        float aspect = (float) minecraft.getWindow().getWidth() / Math.max(1, minecraft.getWindow().getHeight());
        if (screenX < -fieldOnScreen / aspect || screenX > 1 + fieldOnScreen / aspect
                || screenY < -fieldOnScreen || screenY > 1 + fieldOnScreen) return;
        float coreOnScreen = GravityLens.screenRadius(coreBlocks, distance, focal);
        float seconds = age / 20f;
        float finalStrength = strength, finalFlash = flash;
        CHAIN.process(partial, effect -> {
            ManagedPostChain.setMatrix(effect, "InvProjMat", invProjection);
            ManagedPostChain.setVec3(effect, "WellScreen", new Vec3(screenX, screenY, 1));
            ManagedPostChain.setVec2(effect, "WellDepth", distance, fieldBlocks);
            ManagedPostChain.setVec2(effect, "WellRadii", fieldOnScreen, coreOnScreen);
            ManagedPostChain.setVec4(effect, "WellState", finalStrength, seconds, field.seed, finalFlash);
        });
    }
}
