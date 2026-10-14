package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onepunchcrafts.client.ClientConfig;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.GarouAscensionSkipIntentPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/**
 * Plays Garou's cosmic ascension on the client. The timing and framing come from
 * {@link GarouAscensionScript}; this class owns only client state: which ascensions are
 * running, the caster's camera and HUD, input lock, sounds and the skip request.
 *
 * <p>The caster sees the whole cinematic. Everyone else nearby sees what happens in their own
 * sky and land (the typhoon, God walking up, the fall) through
 * {@link GarouAscensionPostChainHandler} without losing their camera.
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class GarouAscensionCinematic {
    /** Beyond this distance a bystander no longer sees the sky turn. */
    static final double WORLD_RANGE = 160.0;
    /** Ticks after the start during which the skip key is ignored. */
    static final float SKIP_GRACE = 10;

    private static final class Run {
        final int casterId;
        final GarouAscensionScript.Stage stage;
        final long started;
        final boolean presented;
        float releasedAt = Float.NaN;
        int lastSoundTick = -1;
        boolean skipRequested;

        Run(int casterId, GarouAscensionScript.Stage stage, long started, boolean presented) {
            this.casterId = casterId;
            this.stage = stage;
            this.started = started;
            this.presented = presented;
        }

        float time(long now, float partialTick) { return now - started + partialTick; }
    }

    /** What the post chain draws this frame. */
    public record View(int casterId, GarouAscensionScript.Stage stage, GarouAscensionScript.Frame frame,
                       float worldStrength, boolean presented) {}

    private static final Map<Integer, Run> RUNS = new HashMap<>();

    private GarouAscensionCinematic() {}

    public static void start(int casterId, Vec3 anchor, Vec3 forward) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        boolean own = minecraft.player != null && minecraft.player.getId() == casterId;
        boolean presented = own && ClientConfig.GAROU_ASCENSION_CINEMATIC.get();
        Run run = new Run(casterId, new GarouAscensionScript.Stage(anchor, forward), minecraft.level.getGameTime(), presented);
        RUNS.put(casterId, run);
        // The jump key doubles as "skip", read by its clicks. Vanilla never consumes those (it only
        // asks whether the key is down), so every jump or creative flight earlier in the session is
        // still queued: drop them, or the first tick of the cinematic would skip it.
        if (own) while (minecraft.options.keyJump.consumeClick()) { }
        if (own && !presented) requestSkip(run);
    }

    /** The server handed the form over: natural end or skip. */
    public static void release(int casterId) {
        Minecraft minecraft = Minecraft.getInstance();
        Run run = RUNS.get(casterId);
        if (minecraft.level == null || run == null || !Float.isNaN(run.releasedAt)) return;
        run.releasedAt = minecraft.level.getGameTime() - run.started;
    }

    private static void requestSkip(Run run) {
        if (run.skipRequested || !Float.isNaN(run.releasedAt)) return;
        run.skipRequested = true;
        NetworkRegister.sendToServer(new GarouAscensionSkipIntentPacket());
    }

    /** The local player's own presented ascension, if it is playing. */
    private static Run ownRun() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return null;
        Run run = RUNS.get(minecraft.player.getId());
        return run != null && run.presented ? run : null;
    }

    private static GarouAscensionScript.Frame frame(Run run, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return null;
        return GarouAscensionScript.frame(stage(run, partialTick), run.time(minecraft.level.getGameTime(), partialTick),
                run.releasedAt, run.presented ? GarouMoonPanels.panels() : java.util.List.of(), screenAspect());
    }

    /** The window's width over its height: the match from the 3D Moon to a drawn panel depends on it. */
    private static float screenAspect() {
        var window = Minecraft.getInstance().getWindow();
        return window.getHeight() > 0 ? window.getWidth() / (float) window.getHeight() : 16 / 9f;
    }

    /**
     * Where the ascension is staged this frame: at the caster's feet as they are now, facing the way
     * they faced at the start. The crater drops him several blocks at the impact, and everything
     * after it (his hand, the Sun and the Moon coming down into it, the camera) has to go with him.
     */
    private static GarouAscensionScript.Stage stage(Run run, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity caster = minecraft.level == null ? null : minecraft.level.getEntity(run.casterId);
        if (caster == null) return run.stage;
        return new GarouAscensionScript.Stage(caster.getPosition(partialTick), run.stage.forward());
    }

    /** The caster's camera override, or null; read by the camera mixin. */
    public static GarouAscensionScript.Shot cameraShot(float partialTick) {
        Run run = ownRun();
        if (run == null) return null;
        GarouAscensionScript.Frame frame = frame(run, partialTick);
        return frame == null || frame.shot().weight() <= 0 ? null : frame.shot();
    }

    /** The ascension the post chain should draw: the caster's own, otherwise the nearest in range. */
    public static View view(Vec3 camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || RUNS.isEmpty()) return null;
        Run chosen = ownRun();
        double best = Double.MAX_VALUE;
        if (chosen == null) {
            for (Run run : RUNS.values()) {
                double distance = run.stage.anchor().distanceTo(camera);
                if (distance < WORLD_RANGE && distance < best) {
                    best = distance;
                    chosen = run;
                }
            }
        }
        if (chosen == null) return null;
        GarouAscensionScript.Frame frame = frame(chosen, partialTick);
        if (frame == null) return null;
        float strength = chosen.presented ? 1
                : (float) (1 - Mth.clamp((chosen.stage.anchor().distanceTo(camera) - 48) / (WORLD_RANGE - 48), 0, 1));
        return new View(chosen.casterId, stage(chosen, partialTick), frame, strength, chosen.presented);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            RUNS.clear();
            return;
        }
        if (RUNS.isEmpty()) return;
        long now = minecraft.level.getGameTime();
        Iterator<Run> iterator = RUNS.values().iterator();
        while (iterator.hasNext()) {
            Run run = iterator.next();
            float time = run.time(now, 0);
            if (GarouAscensionScript.finished(time, run.releasedAt)) {
                iterator.remove();
                continue;
            }
            playSounds(minecraft, run, (int) time);
        }
        Run own = ownRun();
        if (own != null) {
            // Jump is locked during the ascension, so its key doubles as "skip": a fresh press, and
            // not in the first half second, so a jump that was already on its way does not count.
            boolean pressed = false;
            while (minecraft.options.keyJump.consumeClick()) pressed = true;
            if (pressed && own.time(now, 0) > SKIP_GRACE) {
                com.onepunchcrafts.OnePunchCrafts.LOGGER.debug("[garou ascension] skip requested at tick {}", own.time(now, 0));
                requestSkip(own);
            }
        }
    }

    private static void playSounds(Minecraft minecraft, Run run, int tick) {
        for (int t = run.lastSoundTick + 1; t <= tick; t++) {
            if (!Float.isNaN(run.releasedAt) && t >= run.releasedAt) break;
            // his footsteps, while God walks to him
            if (t > GarouAscensionScript.ARRIVE_AT + 10 && t < GarouAscensionScript.ZOOM_OUT_AT && (t - GarouAscensionScript.ARRIVE_AT) % 15 == 0)
                play(minecraft, run, SoundEvents.WARDEN_STEP, 1.0f, 0.4f);
            // a chime for every ring of galaxies the lines of light reach, coming faster and faster
            if (t > GarouAscensionScript.WEB_AT && t < GarouAscensionScript.ZOOM_IN_AT
                    && (int) GarouAscensionScript.webReach(t) > (int) GarouAscensionScript.webReach(t - 1))
                play(minecraft, run, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 0.6f + GarouAscensionScript.webReach(t) * 0.04f);
            // a page turning at each cut between the chapter's panels
            if (run.presented && GarouMoonPanels.present()) {
                for (int i = 1; i < Math.min(GarouAscensionScript.PANEL_AT.length, GarouMoonPanels.panels().size()); i++)
                    if (t == GarouAscensionScript.PANEL_AT[i]) play(minecraft, run, SoundEvents.BOOK_PAGE_TURN, 1.0f, 0.8f);
            }
            switch (t) {
                case 0, 22, 40 -> play(minecraft, run, SoundEvents.WARDEN_HEARTBEAT, 1.0f, 0.6f);
                case GarouAscensionScript.TYPHOON_AT -> play(minecraft, run, SoundEvents.ELYTRA_FLYING, 1.0f, 0.5f);
                case GarouAscensionScript.MOON_AT -> play(minecraft, run, SoundEvents.BEACON_ACTIVATE, 1.0f, 0.5f);
                case GarouAscensionScript.POINT_AT -> play(minecraft, run, SoundEvents.WARDEN_ROAR, 0.6f, 0.45f);
                case GarouAscensionScript.ARRIVE_AT -> play(minecraft, run, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0f, 0.6f);
                case GarouAscensionScript.ZOOM_OUT_AT -> play(minecraft, run, SoundEvents.END_PORTAL_SPAWN, 0.8f, 0.5f);
                case GarouAscensionScript.UNIVERSE_AT -> play(minecraft, run, SoundEvents.BEACON_AMBIENT, 1.0f, 0.5f);
                case GarouAscensionScript.WEB_AT -> play(minecraft, run, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
                case GarouAscensionScript.ZOOM_IN_AT -> play(minecraft, run, SoundEvents.BEACON_POWER_SELECT, 1.0f, 0.5f);
                case GarouAscensionScript.MOON_TEXT_AT -> play(minecraft, run, SoundEvents.BELL_RESONATE, 1.0f, 0.5f);
                case GarouAscensionScript.FALL_AT -> play(minecraft, run, SoundEvents.WARDEN_SONIC_CHARGE, 1.0f, 0.6f);
                case GarouAscensionScript.IMPACT_AT -> play(minecraft, run, SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 0.5f);
                case GarouAscensionScript.GIFTS_AT -> play(minecraft, run, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.4f);
                case GarouAscensionScript.CRUSH_AT + 6 -> play(minecraft, run, SoundEvents.GLASS_BREAK, 1.0f, 0.5f);
                case GarouAscensionScript.CRUSH_AT + 8 -> play(minecraft, run, SoundEvents.TOTEM_USE, 0.6f, 0.7f);
                default -> { }
            }
        }
        run.lastSoundTick = Math.max(run.lastSoundTick, tick);
    }

    private static void play(Minecraft minecraft, Run run, SoundEvent sound, float volume, float pitch) {
        Vec3 at = run.stage.head();
        minecraft.level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    // ---------------------------------------------------------------- the caster's camera

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        GarouAscensionScript.Shot shot = cameraShot((float) event.getPartialTick());
        if (shot != null) event.setFOV(Mth.lerp(shot.weight(), event.getFOV(), shot.fov()));
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        GarouAscensionScript.Shot shot = cameraShot((float) event.getPartialTick());
        if (shot != null) event.setRoll(Mth.lerp(shot.weight(), event.getRoll(), shot.roll()));
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        if (cameraShot(event.getPartialTick()) != null) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- the caster is rooted

    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        Run run = ownRun();
        if (run == null || !Float.isNaN(run.releasedAt)) return;
        event.getInput().forwardImpulse = 0;
        event.getInput().leftImpulse = 0;
        event.getInput().up = event.getInput().down = event.getInput().left = event.getInput().right = false;
        event.getInput().jumping = false;
        event.getInput().shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        Run run = ownRun();
        if (run != null && Float.isNaN(run.releasedAt)) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- the caster's HUD

    @SubscribeEvent
    public static void hideHud(RenderGuiOverlayEvent.Pre event) {
        if (cameraShot(event.getPartialTick()) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        Run run = ownRun();
        if (run == null) return;
        GarouAscensionScript.Frame frame = frame(run, event.getPartialTick());
        if (frame == null || frame.shot().weight() <= 0 && frame.title() <= 0) return;
        Minecraft minecraft = Minecraft.getInstance();
        GuiGraphics graphics = event.getGuiGraphics();
        Font font = minecraft.font;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float time = run.time(minecraft.level.getGameTime(), event.getPartialTick());
        float weight = frame.shot().weight();
        boolean released = frame.beat() == GarouAscensionScript.Beat.RELEASE;

        // Letterbox bars.
        float bars = frame.panel() == null ? 1 : frame.panel().bars();
        int bar = (int) (height * 0.11f * GarouAscensionScript.smooth(time, 0, 12) * weight * bars);
        if (bar > 0) {
            graphics.fill(0, 0, width, bar, 0xFF000000);
            graphics.fill(0, height - bar, width, height, 0xFF000000);
        }

        // Manga sound effects, inked black on white.
        if (!released && time >= GarouAscensionScript.TYPHOON_AT && time < GarouAscensionScript.MOON_AT)
            rumble(graphics, font, "ゴ", width - 46, height / 2 - 60, 4, time, 3.2f);
        if (!released && time >= GarouAscensionScript.FALL_AT && time < GarouAscensionScript.IMPACT_AT)
            rumble(graphics, font, "ド", 26, height / 2 - 70, 5, time, 3.6f);
        if (!released && time >= GarouAscensionScript.CRUSH_AT + 6 && time < GarouAscensionScript.CRUSH_AT + 22) {
            float since = time - GarouAscensionScript.CRUSH_AT - 6;
            float scale = 4.5f + since * 0.1f;
            inked(graphics, font, "グシャ", width * 0.68f - font.width("グシャ") * scale / 2f, height * 0.3f, scale,
                    1 - GarouAscensionScript.smooth(since, 10, 16));
        }
        if (!released && time >= GarouAscensionScript.IMPACT_AT) {
            float since = time - GarouAscensionScript.IMPACT_AT;
            if (since < 16) {
                float scale = 6.5f + since * 0.12f;
                inked(graphics, font, "ドンッ", width / 2f - font.width("ドンッ") * scale / 2f, height * 0.38f, scale,
                        1 - GarouAscensionScript.smooth(since, 10, 16));
            }
        }

        // "The Moon watches": large, white, centred on the Moon's face.
        if (frame.moonText() > 0.001f) {
            Component line = Component.translatable("gui.onepunchcrafts.garou_ascension.moon_watches");
            int a = (int) (Mth.clamp(frame.moonText(), 0, 1) * 255) << 24;
            float scale = 3.2f;
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(width / 2f - font.width(line) * scale / 2f, height * 0.72f, 0);
            pose.scale(scale, scale, 1);
            graphics.drawString(font, line, 0, 0, a | 0xFFFFFF, true);
            pose.popPose();
        }

        // The title card: the form's name on a black band, as the chapter's last panel would.
        if (frame.title() > 0.001f) {
            Component name = Component.translatable("technique.garou.cosmic_fear_mode");
            int a = (int) (Mth.clamp(frame.title(), 0, 1) * 255) << 24;
            float scale = 2.6f;
            int bandHeight = (int) (font.lineHeight * scale * 2.4f);
            int y = (int) (height * 0.62f);
            graphics.fill(0, y, width, y + bandHeight, a);
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(width / 2f - font.width(name) * scale / 2f, y + bandHeight * 0.18f, 0);
            pose.scale(scale, scale, 1);
            graphics.drawString(font, name, 0, 0, a | 0xFFFFFF, false);
            pose.popPose();
            Component awakened = Component.translatable("gui.onepunchcrafts.garou_ascension.title_sub");
            graphics.drawString(font, awakened, width / 2 - font.width(awakened) / 2, y + (int) (bandHeight * 0.72f),
                    a | 0xBFBFBF, false);
        }

        if (!released && !run.skipRequested) {
            Component hint = Component.translatable("gui.onepunchcrafts.garou_ascension.skip",
                    minecraft.options.keyJump.getTranslatedKeyMessage());
            graphics.drawString(font, hint, width - font.width(hint) - 8, height - 12, 0xB0FFFFFF, false);
        }
    }

    /** A column of one katakana repeated, shaking like a manga rumble. */
    private static void rumble(GuiGraphics graphics, Font font, String glyph, int x, int y, int count, float time, float scale) {
        for (int i = 0; i < count; i++) {
            float jitterX = (float) Math.sin(time * 2.7 + i * 1.9) * 2.0f;
            float jitterY = (float) Math.cos(time * 3.1 + i * 1.3) * 2.0f;
            inked(graphics, font, glyph, x + jitterX - i * 3, y + i * font.lineHeight * scale * 0.9f + jitterY, scale, 1);
        }
    }

    /** Black letters with a white outline, the way manga sound effects sit on any background. */
    private static void inked(GuiGraphics graphics, Font font, String text, float x, float y, float scale, float alpha) {
        int a = (int) (Mth.clamp(alpha, 0, 1) * 255) << 24;
        if (a == 0) return;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -1; dy <= 1; dy++)
                if (dx != 0 || dy != 0) graphics.drawString(font, text, dx, dy, a | 0xFFFFFF, false);
        graphics.drawString(font, text, 0, 0, a, false);
        pose.popPose();
    }
}
