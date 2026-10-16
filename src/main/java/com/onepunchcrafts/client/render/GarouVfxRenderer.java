package com.onepunchcrafts.client.render;

import com.onepunchcrafts.client.event.ScreenEffectHandler;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.onepunchcrafts.OnePunchCrafts.MODID;
import static com.onepunchcrafts.client.render.VfxQuadBatch.hash;
import static com.onepunchcrafts.client.render.VfxQuadBatch.stableSide;

/**
 * Garou's VFX language is built from directional martial arcs, readable phase
 * trails and a restrained star-field.  It deliberately keeps all continuous
 * geometry client-side: one server packet starts an effect, never a particle
 * packet every tick.
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class GarouVfxRenderer {
    private static final float[] CYAN = {0.12f, 0.74f, 1.0f};
    private static final float[] BLUE = {0.19f, 0.32f, 1.0f};
    private static final float[] VIOLET = {0.67f, 0.20f, 1.0f};
    private static final float[] MAGENTA = {1.0f, 0.18f, 0.79f};
    private static final float[] STAR = {0.86f, 0.93f, 1.0f};

    private record Effect(int casterId, Vec3 origin, Vec3 direction, float scale,
                          int style, int lifeTicks, long started) {}

    private static final List<Effect> EFFECTS = new CopyOnWriteArrayList<>();
    private static final Map<Integer, Vec3> LAST_COSMIC_POSITIONS = new HashMap<>();

    /** Small immutable projection for the fullscreen distortion/flash pass. */
    public record ScreenState(Vec3 origin, int style, float scale, float age, int lifeTicks) {}
    public record PortalState(Vec3 origin, Vec3 direction, float scale, float age, int lifeTicks, boolean combo) {}

    private GarouVfxRenderer() {}

    public static void addEffect(int casterId, Vec3 origin, Vec3 direction,
                                 float scale, int style, int lifeTicks) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        if (style == GarouVfxPacket.WIND_SLASH_LEFT || style == GarouVfxPacket.WIND_SLASH_RIGHT
                || style == GarouVfxPacket.WIND_SLASH_LEVEL) {
            WhirlwindRenderer.cut(casterId, origin, direction, scale, style);
            return;
        }
        if (style >= GarouVfxPacket.GRAVITY_CHARGE && style <= GarouVfxPacket.GRAVITY_COLLAPSE) {
            GravityWellRenderer.event(casterId, origin, style, lifeTicks, scale);
            if (style == GarouVfxPacket.GRAVITY_COLLAPSE) addScreenShake(minecraft, origin, GarouVfxPacket.GRAVITY_KNUCKLE, 1.4f, lifeTicks);
            return;
        }
        if (style >= GarouVfxPacket.CROSS_FANG_FLOW && style <= GarouVfxPacket.CROSS_FANG_DEFLECT) {
            CrossFangRenderer.event(casterId, origin, direction, scale, style);
            // a short kick on every blow marks the assault's rhythm
            addScreenShake(minecraft, origin, style, scale, lifeTicks);
            return;
        }
        if (style >= GarouVfxPacket.GOD_SLAYER_STORM && style <= GarouVfxPacket.GOD_SLAYER_BROKEN) {
            GodSlayerRenderer.event(casterId, origin, direction, scale, style, lifeTicks);
            addScreenShake(minecraft, origin, style, style == GarouVfxPacket.GOD_SLAYER_BEAT ? 1 : scale / 4f, lifeTicks);
            return;
        }
        // the fangs converge on the real impact; a whiff already played its own
        if (style == GarouVfxPacket.CROSS_FANG && CrossFangRenderer.impact(casterId, origin)) return;
        if (style == GarouVfxPacket.WHIRLWIND_CUTS) WhirlwindRenderer.start(casterId, lifeTicks);
        Vec3 safeDirection = direction.lengthSqr() < 1.0e-5 ? new Vec3(0, 0, 1) : direction.normalize();
        if (style == GarouVfxPacket.COSMIC_ASCENSION) {
            GarouAscensionCinematic.start(casterId, origin, safeDirection);
            return;
        }
        // The awakening is the moment the ascension hands the form over.
        if (style == GarouVfxPacket.COSMIC_AWAKENING) GarouAscensionCinematic.release(casterId);
        if (style == GarouVfxPacket.COSMIC_AURA)
            EFFECTS.removeIf(effect -> effect.casterId == casterId && effect.style == style);
        if (style == GarouVfxPacket.COSMIC_END)
            EFFECTS.removeIf(effect -> effect.casterId == casterId && effect.style == GarouVfxPacket.COSMIC_AURA);
        // A bursty fight must never turn into an unbounded render list.
        if (EFFECTS.size() > 96) EFFECTS.remove(0);
        EFFECTS.add(new Effect(casterId, origin, safeDirection, Math.max(0.1f, scale), style,
                Math.max(1, lifeTicks), minecraft.level.getGameTime()));
        if (style == GarouVfxPacket.WATER_COMBO || style == GarouVfxPacket.JAB_IMPACT
                || style == GarouVfxPacket.MARTIAL_FLOW)
            WaterStreamRenderer.start(casterId, style == GarouVfxPacket.JAB_IMPACT ? 8 : lifeTicks,
                    style != GarouVfxPacket.MARTIAL_FLOW);
        addScreenShake(minecraft, origin, style, scale, lifeTicks);
    }

    public static boolean hasCosmicAura(int entityId) {
        return EFFECTS.stream().anyMatch(effect -> effect.casterId == entityId
                && effect.style == GarouVfxPacket.COSMIC_AURA);
    }

    /** The strongest current screen event wins; its world focus is projected by the post chain. */
    public static ScreenState screenState(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return null;
        long now = minecraft.level.getGameTime();
        Effect chosen = null;
        float chosenWeight = 0;
        for (Effect effect : EFFECTS) {
            float age = now - effect.started + partialTick;
            if (age < 0 || age > effect.lifeTicks || !isScreenReactive(effect.style)) continue;
            float weight = screenWeight(effect.style) * effect.scale * (1.0f - age / Math.max(1, effect.lifeTicks));
            if (weight > chosenWeight) {
                chosenWeight = weight;
                chosen = effect;
            }
        }
        return chosen == null ? null : new ScreenState(chosen.origin, chosen.style, chosen.scale,
                now - chosen.started + partialTick, chosen.lifeTicks);
    }

    /** Portal masks use alpha blending rather than the additive lightning batch. */
    public static List<PortalState> portalStates(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return List.of();
        long now = minecraft.level.getGameTime();
        return EFFECTS.stream().filter(effect -> effect.style == GarouVfxPacket.PORTAL
                        || effect.style == GarouVfxPacket.PORTAL_STRIKE || effect.style == GarouVfxPacket.PORTAL_COMBO)
                .map(effect -> new PortalState(effect.origin, effect.direction, effect.scale,
                        now - effect.started + partialTick, effect.lifeTicks,
                        effect.style == GarouVfxPacket.PORTAL_COMBO))
                .filter(effect -> effect.age >= 0 && effect.age <= effect.lifeTicks).toList();
    }

    private static boolean isScreenReactive(int style) {
        return style == GarouVfxPacket.CROSS_IMPACT || style == GarouVfxPacket.CROSS_FANG
                || style == GarouVfxPacket.NUCLEAR_FISSION || style == GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT
                || style == GarouVfxPacket.COSMIC_FEAR_BURST || style == GarouVfxPacket.GAMMA_CHARGE
                || style == GarouVfxPacket.GAMMA_BEAM || style == GarouVfxPacket.GAMMA_IMPACT
                || style == GarouVfxPacket.COPIED_SERIOUS || style == GarouVfxPacket.COSMIC_CALAMITY
                || style == GarouVfxPacket.PORTAL || style == GarouVfxPacket.PORTAL_COMBO;
    }

    private static float screenWeight(int style) {
        return switch (style) {
            case GarouVfxPacket.COSMIC_CALAMITY -> 2.5f;
            case GarouVfxPacket.GAMMA_BEAM, GarouVfxPacket.GAMMA_IMPACT, GarouVfxPacket.COPIED_SERIOUS -> 2.15f;
            case GarouVfxPacket.NUCLEAR_FISSION, GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT -> 1.7f;
            case GarouVfxPacket.CROSS_FANG, GarouVfxPacket.COSMIC_FEAR_BURST -> 1.25f;
            case GarouVfxPacket.GAMMA_CHARGE -> 0.95f;
            default -> 0.7f;
        };
    }

    private static void addScreenShake(Minecraft minecraft, Vec3 origin, int style, float scale, int lifeTicks) {
        float force = switch (style) {
            case GarouVfxPacket.CROSS_IMPACT, GarouVfxPacket.UPPERCUT_IMPACT -> 0.9f;
            case GarouVfxPacket.CROSS_FANG_WATER_HIT, GarouVfxPacket.CROSS_FANG_CUT_HIT -> 0.45f;
            case GarouVfxPacket.GOD_SLAYER_BEAT -> 0.25f;
            case GarouVfxPacket.GOD_SLAYER_FINISH -> 1.6f;
            case GarouVfxPacket.CROSS_FANG, GarouVfxPacket.GOD_SLAYER -> 1.8f;
            case GarouVfxPacket.NUCLEAR_FISSION, GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT -> 3.7f;
            case GarouVfxPacket.GAMMA_IMPACT, GarouVfxPacket.GAMMA_BEAM -> 5.4f;
            case GarouVfxPacket.COPIED_SERIOUS -> 6.1f;
            case GarouVfxPacket.COSMIC_CALAMITY -> 7.6f;
            default -> 0;
        };
        if (force <= 0) return;
        double distance = minecraft.gameRenderer.getMainCamera().getPosition().distanceTo(origin);
        float attenuated = (float) Math.min(force * scale, force * scale * 32.0 / (distance + 10.0));
        ScreenEffectHandler.addEffect(attenuated, Math.max(2, Math.min(10, lifeTicks / 2)),
                force >= 5 ? 0.94f : 0.985f);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            EFFECTS.clear();
            LAST_COSMIC_POSITIONS.clear();
            return;
        }
        long now = minecraft.level.getGameTime();
        EFFECTS.removeIf(effect -> now - effect.started > effect.lifeTicks + 2L);
        emitMotionAfterimages(minecraft, now);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || EFFECTS.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        long now = minecraft.level.getGameTime();
        try (VfxQuadBatch batch = VfxQuadBatch.begin(event)) {
            for (Effect effect : EFFECTS) {
                float age = now - effect.started + event.getPartialTick();
                if (age < 0 || age > effect.lifeTicks) continue;
                Vec3 center = attachedPosition(minecraft, effect, event.getPartialTick());
                switch (effect.style) {
                    case GarouVfxPacket.MARTIAL_FLOW -> { /* Posed water ribbons render with the player. */ }
                    case GarouVfxPacket.ADAPTATION -> adaptation(batch, effect, center, age);
                    case GarouVfxPacket.MONSTERIZE -> monsterize(batch, effect, center, age);
                    case GarouVfxPacket.COSMIC_AWAKENING -> cosmicAwakening(batch, effect, center, age);
                    // Cosmic form is a material on the player model.  Keeping
                    // an idle halo here made it read as loose particles rather
                    // than a precise silhouette; the packet still remains as
                    // the remote player's form-state signal.
                    case GarouVfxPacket.COSMIC_AURA -> { }
                    case GarouVfxPacket.MARTIAL_APPROACH -> martialApproach(batch, effect, age);
                    case GarouVfxPacket.GAMMA_CHARGE -> gammaCharge(batch, effect, center, age);
                    case GarouVfxPacket.GAMMA_BEAM -> gammaBeam(batch, effect, age);
                    case GarouVfxPacket.JAB_IMPACT -> jabImpact(batch, effect, center, age);
                    case GarouVfxPacket.WATER_COMBO -> { /* Posed water ribbons render with the player. */ }
                    case GarouVfxPacket.WHIRLWIND_CUTS -> { /* Cutting planes render from posed wrists. */ }
                    case GarouVfxPacket.CROSS_IMPACT -> crossImpact(batch, effect, center, age);
                    case GarouVfxPacket.SIDE_KICK_IMPACT -> sideKickImpact(batch, effect, center, age);
                    case GarouVfxPacket.UPPERCUT_IMPACT -> uppercutImpact(batch, effect, center, age);
                    case GarouVfxPacket.CROSS_FANG -> crossFang(batch, effect, center, age);
                    case GarouVfxPacket.GOD_SLAYER -> godSlayer(batch, effect, center, age);
                    case GarouVfxPacket.MODE_SCAN -> modeScan(batch, effect, center, age);
                    case GarouVfxPacket.NUCLEAR_CHARGE -> nuclearCharge(batch, effect, center, age, false);
                    case GarouVfxPacket.NUCLEAR_FISSION -> nuclearImpact(batch, effect, center, age, false);
                    case GarouVfxPacket.NUCLEAR_GRAVITY_CHARGE -> nuclearCharge(batch, effect, center, age, true);
                    case GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT -> nuclearImpact(batch, effect, center, age, true);
                    case GarouVfxPacket.GRAVITY_KNUCKLE -> gravityKnuckle(batch, effect, center, age);
                    case GarouVfxPacket.PORTAL, GarouVfxPacket.PORTAL_STRIKE -> portal(batch, effect, center, age, false);
                    case GarouVfxPacket.PORTAL_COMBO -> portal(batch, effect, center, age, true);
                    case GarouVfxPacket.COSMIC_FEAR_BURST -> { /* Dedicated depth-tested shader pass below. */ }
                    case GarouVfxPacket.GAMMA_IMPACT -> gammaImpact(batch, effect, center, age);
                    case GarouVfxPacket.COPIED_SERIOUS -> copiedSerious(batch, effect, center, age);
                    case GarouVfxPacket.COSMIC_CALAMITY -> cosmicCalamity(batch, effect, center, age);
                    case GarouVfxPacket.COSMIC_END -> cosmicEnd(batch, effect, center, age);
                    case GarouVfxPacket.COSMIC_AFTERIMAGE -> cosmicAfterimage(batch, effect, center, age);
                    case GarouVfxPacket.STRIKE_TRAIL -> strikeTrail(batch, effect, age);
                    default -> { }
                }
            }
        }
        var poses=event.getPoseStack();
        Vec3 camera=event.getCamera().getPosition();
        poses.pushPose();
        poses.translate(-camera.x,-camera.y,-camera.z);
        for (Effect effect : EFFECTS) {
            float age=now-effect.started+event.getPartialTick();
            if(effect.style==GarouVfxPacket.COSMIC_FEAR_BURST && age>=0 && age<=effect.lifeTicks)
                CosmicRayBurstRenderer.draw(poses,effect.origin,effect.direction,age,effect.lifeTicks,effect.scale);
        }
        poses.popPose();
    }

    private static Vec3 attachedPosition(Minecraft minecraft, Effect effect, float partialTick) {
        if (effect.style != GarouVfxPacket.ADAPTATION && effect.style != GarouVfxPacket.MONSTERIZE
                && effect.style != GarouVfxPacket.COSMIC_AWAKENING && effect.style != GarouVfxPacket.COSMIC_AURA
                && effect.style != GarouVfxPacket.GAMMA_CHARGE) return effect.origin;
        Entity entity = minecraft.level.getEntity(effect.casterId);
        return entity == null ? effect.origin : entity.getPosition(partialTick).add(0, entity.getBbHeight() * 0.56, 0);
    }

    private static void adaptation(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float rise = age * 0.018f;
        spiral(batch, center.add(0, -0.85 + rise, 0), side, up, 0.38f, 1.25f,
                2.7, age * 0.32, CYAN, 0.58f * fade);
        spiral(batch, center.add(0, 0.7 - rise, 0), side.scale(-1), up, 0.28f, 1.0f,
                2.4, -age * 0.42, STAR, 0.5f * fade);
        batch.ring(center, side, up, 0.35f + age * 0.026f, 18,
                CYAN[0], CYAN[1], CYAN[2], 0.3f * fade, age * 0.4f);
    }

    private static void monsterize(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = 0.45f + age * 0.105f;
        batch.ring(center.add(0, -0.9, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), radius,
                0.05f, 24, VIOLET[0], VIOLET[1], VIOLET[2], 0.62f * fade, -age * 0.18f);
        for (int i = 0; i < 18; i++) {
            float seed = hash(seed(effect, i));
            Vec3 axis = side.scale(seed - 0.5).add(up.scale(hash(seed(effect, i + 20)) - 0.5)).normalize();
            Vec3 start = center.add(axis.scale(0.3 + seed * 0.4));
            batch.strip(start, start.add(axis.scale(0.6 + seed * (1.5 + age * 0.08))), 0.025f,
                    MAGENTA[0], MAGENTA[1], MAGENTA[2], 0.34f * fade);
        }
    }

    private static void cosmicAwakening(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 forward = effect.direction;
        Vec3 side = stableSide(forward);
        Vec3 up = side.cross(forward).normalize();
        float radius = effect.scale * (0.45f + age * 0.115f);
        batch.ring(center, side, up, radius, 0.05f, 30, VIOLET[0], VIOLET[1], VIOLET[2], 0.55f * fade, age * 0.3f);
        batch.ring(center, forward, up, radius * 0.78f, 0.032f, 24, BLUE[0], BLUE[1], BLUE[2], 0.44f * fade, -age * 0.42f);
        batch.ring(center, side, forward, radius * 0.60f, 0.022f, 20, STAR[0], STAR[1], STAR[2], 0.42f * fade, age * 0.58f);
        for (int i = 0; i < 32; i++) {
            Vec3 ray = starDirection(effect, i, side, up, forward);
            float length = radius * (0.75f + hash(seed(effect, i + 60)) * 0.9f);
            batch.strip(center.add(ray.scale(radius * 0.12)), center.add(ray.scale(length)), 0.014f,
                    STAR[0], STAR[1], STAR[2], 0.38f * fade);
            if (i % 3 == 0) batch.billboard(center.add(ray.scale(length)), 0.035f + 0.04f * fade,
                    STAR[0], STAR[1], STAR[2], 0.7f * fade);
        }
    }

    private static void cosmicAura(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float pulse = (float) (0.5 + 0.5 * Math.sin(age * 0.22));
        float ramp = Math.min(1.0f, age / 16.0f);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        for (int shell = 0; shell < 3; shell++) {
            float radius = 0.85f + shell * 0.34f + pulse * 0.12f;
            arc(batch, center.add(0, (shell - 1) * 0.48, 0), side, up, radius, 0.018f,
                    age * (0.07 + shell * 0.025), 1.65, 12, shell == 0 ? BLUE : VIOLET,
                    (0.13f - shell * 0.022f) * ramp);
        }
        for (int i = 0; i < 13; i++) {
            float phase = hash(seed(effect, i)) * (float) (Math.PI * 2) + age * (0.08f + i % 3 * 0.025f);
            float height = (hash(seed(effect, i + 30)) - 0.5f) * 2.6f;
            float radius = 0.55f + hash(seed(effect, i + 45)) * 1.0f;
            Vec3 point = center.add(side.scale(Math.cos(phase) * radius)).add(up.scale(Math.sin(phase) * radius)).add(0, height, 0);
            batch.billboard(point, 0.025f + hash(seed(effect, i + 70)) * 0.032f,
                    STAR[0], STAR[1], STAR[2], (0.20f + pulse * 0.15f) * ramp);
        }
    }

    private static void martialApproach(VfxQuadBatch batch, Effect effect, float age) {
        float fade = fade(effect, age);
        double length = Math.max(1.0, effect.scale);
        Vec3 end = effect.origin.add(effect.direction.scale(length));
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        batch.strip(effect.origin, end, 0.06f, CYAN[0], CYAN[1], CYAN[2], 0.68f * fade);
        batch.strip(effect.origin, end, 0.19f, BLUE[0], BLUE[1], BLUE[2], 0.16f * fade);
        for (int i = 0; i < 7; i++) {
            double progress = (i + 0.25) / 7.0;
            Vec3 ghost = effect.origin.lerp(end, progress).add(side.scale((hash(seed(effect, i)) - 0.5) * 0.34))
                    .add(up.scale((hash(seed(effect, i + 9)) - 0.5) * 0.38));
            phaseSilhouette(batch, ghost, effect.direction, 0.18f + 0.06f * fade,
                    i % 2 == 0 ? CYAN : BLUE, 0.26f * fade);
        }
    }

    /**
     * A visual trail is authored from the anatomical strike anchor to the real
     * target contact. It is intentionally a narrow pressure line, never a
     * visible proxy for the (larger) gameplay hit volume.
     */
    private static void strikeTrail(VfxQuadBatch batch, Effect effect, float age) {
        float fade = fade(effect, age);
        Vec3 end = effect.origin.add(effect.direction.scale(effect.scale));
        batch.strip(effect.origin, end, 0.014f, STAR[0], STAR[1], STAR[2], 0.74f * fade);
        batch.strip(effect.origin, end, 0.038f, CYAN[0], CYAN[1], CYAN[2], 0.16f * fade);
    }

    private static void gammaCharge(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float progress = Mth.clamp(age / effect.lifeTicks, 0, 1);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = 2.4f * (1 - progress) + 0.28f;
        for (int i = 0; i < 28; i++) {
            Vec3 ray = starDirection(effect, i, side, up, effect.direction);
            float twist = (hash(seed(effect, i + 30)) - 0.5f) * 0.3f;
            Vec3 outer = center.add(ray.scale(radius + twist));
            Vec3 inner = center.add(ray.scale(radius * (0.19f + progress * 0.17f)));
            batch.strip(outer, inner, 0.016f + progress * 0.018f,
                    VIOLET[0], VIOLET[1], VIOLET[2], 0.32f + progress * 0.34f);
        }
        batch.ring(center, side, up, radius * 0.68f, 0.035f, 24,
                MAGENTA[0], MAGENTA[1], MAGENTA[2], 0.38f + progress * 0.32f, -age * 0.35f);
        batch.billboard(center, 0.12f + progress * 0.45f, STAR[0], STAR[1], STAR[2], 0.28f + progress * 0.45f);
    }

    private static void gammaBeam(VfxQuadBatch batch, Effect effect, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        Vec3 end = effect.origin.add(effect.direction.scale(effect.scale));
        float pulse = (float) (0.7 + 0.3 * Math.sin(age * 1.7));
        batch.strip(effect.origin, end, 0.055f * pulse, STAR[0], STAR[1], STAR[2], 0.95f * fade);
        batch.strip(effect.origin, end, 0.20f * pulse, MAGENTA[0], MAGENTA[1], MAGENTA[2], 0.62f * fade);
        batch.strip(effect.origin, end, 0.56f * pulse, VIOLET[0], VIOLET[1], VIOLET[2], 0.16f * fade);
        for (int i = 0; i < 12; i++) {
            double t = (i + 0.5) / 12.0;
            Vec3 center = effect.origin.lerp(end, t);
            batch.ring(center, side, up, 0.22f + 0.45f * (float) t, 12,
                    STAR[0], STAR[1], STAR[2], (0.22f - 0.012f * i) * fade, age * 0.35f + i);
        }
        batch.billboard(end, 0.45f + 0.4f * pulse, STAR[0], STAR[1], STAR[2], 0.64f * fade);
    }

    /** One-frame readability: a compact flash, a contact ripple and a phase trace — never a fireball. */
    private static void jabImpact(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        batch.billboard(center, 0.10f + age * 0.018f, STAR[0], STAR[1], STAR[2], 0.9f * fade);
        batch.strip(center.subtract(effect.direction.scale(0.42)), center.add(effect.direction.scale(0.16)), 0.022f,
                CYAN[0], CYAN[1], CYAN[2], 0.65f * fade);
        batch.ring(center, side, up, 0.12f + age * 0.055f, 12,
                CYAN[0], CYAN[1], CYAN[2], 0.30f * fade, 0);
    }

    /** Smooth, almost liquid redirection lines — intentionally unlike the dry Whirlwind cuts. */
    private static void whirlwindCuts(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        for (int cut = 0; cut < 10; cut++) {
            float phase = hash(seed(effect, cut)) * 6.283f + age * 0.48f;
            Vec3 radial = side.scale(Math.cos(phase)).add(up.scale(Math.sin(phase)));
            Vec3 tangent = radial.cross(effect.direction).normalize();
            float radius = 0.35f + hash(seed(effect, cut + 30)) * 1.45f;
            Vec3 point = center.add(radial.scale(radius));
            batch.strip(point.subtract(tangent.scale(0.32)), point.add(tangent.scale(0.72 + age * 0.025)),
                    0.012f, STAR[0], STAR[1], STAR[2], (0.58f - cut * 0.025f) * fade);
        }
    }

    private static void crossImpact(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * (0.18f + age * 0.115f);
        batch.billboard(center, 0.20f + age * 0.05f, STAR[0], STAR[1], STAR[2], 0.72f * fade);
        batch.ring(center, side, up, radius, 0.026f, 28, STAR[0], STAR[1], STAR[2], 0.62f * fade, 0);
        batch.ring(center.add(effect.direction.scale(-0.08)), side, up, radius * 1.45f, 0.015f, 28,
                CYAN[0], CYAN[1], CYAN[2], 0.22f * fade, age * 0.2f);
    }

    private static void sideKickImpact(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        arc(batch, center, side, up, 0.52f + age * 0.07f, 0.032f, -1.35 + age * 0.45, 2.0,
                18, CYAN, 0.72f * fade);
        batch.strip(center.subtract(effect.direction.scale(0.55)), center.add(effect.direction.scale(0.72)), 0.035f,
                STAR[0], STAR[1], STAR[2], 0.42f * fade);
    }

    private static void uppercutImpact(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 side = stableSide(effect.direction);
        Vec3 top = center.add(up.scale(0.55 + age * 0.22));
        batch.strip(center.add(0, -0.20, 0), top, 0.055f, STAR[0], STAR[1], STAR[2], 0.72f * fade);
        batch.strip(center.add(side.scale(0.25)), top.add(side.scale(0.12)), 0.018f,
                CYAN[0], CYAN[1], CYAN[2], 0.42f * fade);
        batch.ring(top, side, effect.direction, 0.25f + age * 0.075f, 16,
                CYAN[0], CYAN[1], CYAN[2], 0.36f * fade, age * 0.1f);
    }

    private static void crossFang(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * (0.75f + age * 0.055f);
        arc(batch, center, side, up, radius, 0.028f, -1.25 + age * 0.24, 1.95, 20, CYAN, 0.72f * fade);
        arc(batch, center, side, up, radius, 0.022f, 2.0 - age * 0.24, -1.95, 20, STAR, 0.72f * fade);
        if (age < 3) batch.billboard(center, effect.scale * (0.36f + age * 0.07f),
                STAR[0], STAR[1], STAR[2], 0.90f * fade);
        batch.ring(center, side, up, radius * 0.5f + age * 0.06f, 20,
                VIOLET[0], VIOLET[1], VIOLET[2], 0.34f * fade, 0);
    }

    private static void godSlayer(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        for (int i = 0; i < 9; i++) {
            float angle = hash(seed(effect, i)) * 6.283f + age * 0.08f;
            float radius = 1.0f + hash(seed(effect, i + 20)) * 1.7f;
            Vec3 ghost = center.add(side.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
            phaseSilhouette(batch, ghost, effect.direction, 0.30f + hash(seed(effect, i + 50)) * 0.08f,
                    i % 2 == 0 ? BLUE : VIOLET, (0.32f - i * 0.018f) * fade);
            batch.strip(ghost, center, 0.011f, STAR[0], STAR[1], STAR[2], 0.30f * fade);
        }
        if (age < 2) batch.billboard(center, 0.42f, STAR[0], STAR[1], STAR[2], 0.55f * fade);
    }

    private static void modeScan(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * (0.35f + age * 0.08f);
        batch.ring(center, side, up, radius, 18, CYAN[0], CYAN[1], CYAN[2], 0.46f * fade, age * 0.3f);
        batch.ring(center, effect.direction, up, radius * 0.76f, 14, STAR[0], STAR[1], STAR[2], 0.34f * fade, -age * 0.38f);
        for (int i = 0; i < 8; i++) {
            Vec3 point = center.add(side.scale((hash(seed(effect, i)) - 0.5) * radius * 1.7))
                    .add(up.scale((hash(seed(effect, i + 12)) - 0.5) * radius * 1.7));
            batch.billboard(point, 0.035f, CYAN[0], CYAN[1], CYAN[2], 0.55f * fade);
        }
    }

    private static void nuclearCharge(VfxQuadBatch batch, Effect effect, Vec3 center, float age, boolean gravity) {
        float p = Mth.clamp(age / effect.lifeTicks, 0, 1);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float outer = effect.scale * (2.6f - p * 2.1f);
        for (int i = 0; i < 30; i++) {
            Vec3 ray = starDirection(effect, i, side, up, effect.direction);
            Vec3 from = center.add(ray.scale(outer * (0.6f + hash(seed(effect, i + 40)) * 0.6f)));
            Vec3 to = center.add(ray.scale(0.12f + p * 0.22f));
            batch.strip(from, to, 0.012f + p * 0.018f, STAR[0], STAR[1], STAR[2], 0.28f + p * 0.42f);
        }
        batch.billboard(center, 0.10f + p * 0.3f, STAR[0], STAR[1], STAR[2], 0.38f + p * 0.45f);
        if (gravity) batch.ring(center, side, up, outer * 0.55f, 24,
                VIOLET[0], VIOLET[1], VIOLET[2], 0.42f, -age * 0.44f);
    }

    private static void nuclearImpact(VfxQuadBatch batch, Effect effect, Vec3 center, float age, boolean gravity) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * (0.25f + age * 0.16f);
        batch.billboard(center, effect.scale * (0.32f + age * 0.10f), STAR[0], STAR[1], STAR[2], 0.90f * fade);
        batch.ring(center, side, up, radius, 0.048f, 32, STAR[0], STAR[1], STAR[2], 0.70f * fade, 0);
        batch.ring(center, side, up, radius * 1.65f, 0.028f, 32,
                gravity ? VIOLET[0] : MAGENTA[0], gravity ? VIOLET[1] : MAGENTA[1], gravity ? VIOLET[2] : MAGENTA[2],
                0.42f * fade, age * 0.16f);
        for (int i = 0; i < 24; i++) {
            Vec3 ray = starDirection(effect, i, side, up, effect.direction);
            batch.strip(center.add(ray.scale(radius * 0.15)), center.add(ray.scale(radius * (0.7f + hash(seed(effect, i + 50))))),
                    0.018f, STAR[0], STAR[1], STAR[2], 0.36f * fade);
        }
    }

    private static void gravityKnuckle(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * (1.7f - age * 0.07f);
        for (int i = 0; i < 16; i++) {
            Vec3 ray = starDirection(effect, i, side, up, effect.direction);
            Vec3 outer = center.add(ray.scale(Math.max(0.22f, radius)));
            batch.strip(outer, center.add(ray.scale(0.12)), 0.016f, VIOLET[0], VIOLET[1], VIOLET[2], 0.38f * fade);
        }
        batch.ring(center, side, up, Math.max(0.18f, radius * 0.48f), 24,
                STAR[0], STAR[1], STAR[2], 0.42f * fade, -age * 0.36f);
    }

    private static void portal(VfxQuadBatch batch, Effect effect, Vec3 center, float age, boolean combo) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * (0.42f + Math.min(age, 5) * 0.10f);
        batch.ring(center, side, up, radius, 0.045f, 32, STAR[0], STAR[1], STAR[2], 0.84f * fade, age * 0.24f);
        batch.ring(center, side, up, radius * 1.15f, 0.022f, 32, VIOLET[0], VIOLET[1], VIOLET[2], 0.56f * fade, -age * 0.35f);
        for (int i = 0; i < (combo ? 18 : 9); i++) {
            float a = hash(seed(effect, i)) * 6.283f + age * 0.08f;
            Vec3 rim = center.add(side.scale(Math.cos(a) * radius)).add(up.scale(Math.sin(a) * radius));
            batch.strip(rim, center.add(effect.direction.scale((hash(seed(effect, i + 20)) - 0.5) * 0.14)), 0.012f,
                    BLUE[0], BLUE[1], BLUE[2], 0.26f * fade);
        }
    }

    private static void gammaImpact(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        nuclearImpact(batch, effect, center, age, false);
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        batch.ring(center, side, up, effect.scale * (0.65f + age * 0.10f), 36,
                MAGENTA[0], MAGENTA[1], MAGENTA[2], 0.28f * fade, age * 0.5f);
    }

    private static void copiedSerious(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        if (age < 2.0f) batch.strip(center.subtract(effect.direction.scale(0.2)),
                center.add(effect.direction.scale(effect.scale * 9)), 0.030f, STAR[0], STAR[1], STAR[2], 0.95f * fade);
        float radius = effect.scale * (0.3f + age * 0.20f);
        batch.ring(center, side, up, radius, 0.045f, 34, STAR[0], STAR[1], STAR[2], 0.68f * fade, 0);
        batch.ring(center, side, up, radius * 1.55f, 0.020f, 34, BLUE[0], BLUE[1], BLUE[2], 0.25f * fade, 0);
    }

    private static void cosmicCalamity(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * (0.55f + age * 0.065f);
        for (int shell = 0; shell < 4; shell++) {
            batch.ring(center, side, up, radius * (0.55f + shell * 0.27f), 0.028f, 36,
                    shell % 2 == 0 ? STAR[0] : VIOLET[0], shell % 2 == 0 ? STAR[1] : VIOLET[1], shell % 2 == 0 ? STAR[2] : VIOLET[2],
                    (0.42f - shell * 0.06f) * fade, age * (shell % 2 == 0 ? 0.22f : -0.17f));
        }
        for (int i = 0; i < 28; i++) {
            Vec3 ray = starDirection(effect, i, side, up, effect.direction);
            batch.strip(center.add(ray.scale(radius * 0.12)), center.add(ray.scale(radius * (0.6f + hash(seed(effect, i + 33))))),
                    0.018f, STAR[0], STAR[1], STAR[2], 0.26f * fade);
        }
    }

    private static void cosmicEnd(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        Vec3 side = stableSide(effect.direction);
        Vec3 up = side.cross(effect.direction).normalize();
        float radius = effect.scale * Math.max(0.08f, 1.8f - age * 0.12f);
        batch.ring(center, side, up, radius, 30, VIOLET[0], VIOLET[1], VIOLET[2], 0.60f * fade, -age * 0.35f);
        batch.ring(center, side, up, radius * 0.65f, 22, STAR[0], STAR[1], STAR[2], 0.40f * fade, age * 0.42f);
    }

    private static void cosmicAfterimage(VfxQuadBatch batch, Effect effect, Vec3 center, float age) {
        float fade = fade(effect, age);
        phaseSilhouette(batch, center, effect.direction, effect.scale * (0.72f + age * 0.03f),
                VIOLET, 0.34f * fade);
        batch.billboard(center.add(0, effect.scale * 1.15f, 0), effect.scale * 0.12f,
                STAR[0], STAR[1], STAR[2], 0.26f * fade);
    }

    /** Passive fast-movement trails, entirely client-local and bounded by the aura state. */
    private static void emitMotionAfterimages(Minecraft minecraft, long now) {
        for (Effect aura : EFFECTS) {
            if (aura.style != GarouVfxPacket.COSMIC_AURA) continue;
            Entity entity = minecraft.level.getEntity(aura.casterId);
            if (entity == null) continue;
            Vec3 current = entity.position();
            Vec3 previous = LAST_COSMIC_POSITIONS.put(aura.casterId, current);
            if (previous == null) continue;
            Vec3 travel = current.subtract(previous);
            if (travel.lengthSqr() < 0.14) continue;
            if (EFFECTS.size() > 96) EFFECTS.remove(0);
            EFFECTS.add(new Effect(aura.casterId, previous.add(0, entity.getBbHeight() * 0.52, 0),
                    travel.normalize(), 0.52f, GarouVfxPacket.COSMIC_AFTERIMAGE, 5, now));
        }
    }

    /** An intentionally abstract humanoid trace: legible at speed without redrawing a player model. */
    private static void phaseSilhouette(VfxQuadBatch batch, Vec3 center, Vec3 forward, float scale, float[] color, float alpha) {
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 shoulder = center.add(0, scale * 1.3, 0);
        Vec3 head = center.add(0, scale * 1.85, 0);
        Vec3 hip = center.add(0, scale * 0.55, 0);
        Vec3 side = stableSide(forward).scale(scale * 0.58);
        batch.strip(hip, shoulder, scale * 0.22f, color[0], color[1], color[2], alpha);
        batch.billboard(head, scale * 0.34f, color[0], color[1], color[2], alpha * 0.75f);
        batch.strip(shoulder.subtract(side), hip.add(side.scale(0.45)), scale * 0.09f, color[0], color[1], color[2], alpha * 0.8f);
        batch.strip(shoulder.add(side), hip.subtract(side.scale(0.45)), scale * 0.09f, color[0], color[1], color[2], alpha * 0.8f);
        batch.strip(hip, hip.add(up.scale(-scale)).add(side.scale(0.34)), scale * 0.10f, color[0], color[1], color[2], alpha * 0.75f);
        batch.strip(hip, hip.add(up.scale(-scale)).subtract(side.scale(0.34)), scale * 0.10f, color[0], color[1], color[2], alpha * 0.75f);
    }

    private static void spiral(VfxQuadBatch batch, Vec3 center, Vec3 side, Vec3 up, float inner, float outer,
                               double turns, double phase, float[] color, float alpha) {
        Vec3 previous = null;
        int segments = 30;
        for (int i = 0; i <= segments; i++) {
            double t = i / (double) segments;
            double angle = phase + turns * Math.PI * 2 * t;
            double radius = Mth.lerp((float) t, inner, outer);
            Vec3 point = center.add(side.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
            if (previous != null) batch.strip(previous, point, 0.018f, color[0], color[1], color[2], alpha * (float) (1 - t * 0.35));
            previous = point;
        }
    }

    private static void arc(VfxQuadBatch batch, Vec3 center, Vec3 side, Vec3 up, float radius, float width,
                            double start, double sweep, int segments, float[] color, float alpha) {
        Vec3 previous = null;
        for (int i = 0; i <= segments; i++) {
            double angle = start + sweep * i / segments;
            Vec3 point = center.add(side.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
            if (previous != null) batch.strip(previous, point, width, color[0], color[1], color[2], alpha);
            previous = point;
        }
    }

    private static Vec3 starDirection(Effect effect, int index, Vec3 side, Vec3 up, Vec3 forward) {
        double theta = hash(seed(effect, index)) * Math.PI * 2;
        double z = hash(seed(effect, index + 100)) * 2 - 1;
        double radial = Math.sqrt(Math.max(0, 1 - z * z));
        return side.scale(Math.cos(theta) * radial).add(up.scale(Math.sin(theta) * radial)).add(forward.scale(z)).normalize();
    }

    private static int seed(Effect effect, int offset) {
        return effect.casterId * 4099 + (int) effect.started * 31 + effect.style * 521 + offset;
    }

    private static float fade(Effect effect, float age) {
        float progress = Mth.clamp(age / Math.max(1, effect.lifeTicks), 0, 1);
        return (1 - progress) * (1 - progress);
    }
}
