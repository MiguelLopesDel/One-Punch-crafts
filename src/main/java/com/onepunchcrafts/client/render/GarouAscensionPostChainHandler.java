package com.onepunchcrafts.client.render;

import com.onepunchcrafts.client.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import static com.onepunchcrafts.OnePunchCrafts.MODID;
import static com.onepunchcrafts.client.render.ManagedPostChain.setFloat;
import static com.onepunchcrafts.client.render.ManagedPostChain.setMatrix;
import static com.onepunchcrafts.client.render.ManagedPostChain.setVec2;
import static com.onepunchcrafts.client.render.ManagedPostChain.setVec3;
import static com.onepunchcrafts.client.render.ManagedPostChain.setVec4;

/**
 * Feeds {@code garou_ascension.json}: Garou's sky, the cloud disk, God's mass and hand and the
 * column of light over the reconstructed world; the space cut with the real Earth, Moon and
 * planets; the manga ink filter; and the frozen panel.
 *
 * <p>Runs after the whole level so the ink also covers entities, particles and weather.
 * Every world position is sent camera-relative to keep float precision far from the origin.
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class GarouAscensionPostChainHandler {
    /*
     * One chain per kind of scene, each running only its scene's program (see the top of
     * garou_ascension.fsh): the land; the hand-overs between the land and space; the Moon, the
     * panels and the solar system; and the universe of galaxies, drawn at half the screen's
     * resolution (dots and thin lines of light on black: the loss does not show, the 4x does).
     */
    private static final ManagedPostChain WORLD = new ManagedPostChain(
            new ResourceLocation(MODID, "shaders/post/garou_ascension_world.json"), "Garou Ascension (world)");
    private static final ManagedPostChain DISSOLVE = new ManagedPostChain(
            new ResourceLocation(MODID, "shaders/post/garou_ascension_dissolve.json"), "Garou Ascension (dissolve)");
    private static final ManagedPostChain SPACE = new ManagedPostChain(
            new ResourceLocation(MODID, "shaders/post/garou_ascension_space.json"), "Garou Ascension (space)");
    private static final ManagedPostChain UNIVERSE = new ManagedPostChain(
            new ResourceLocation(MODID, "shaders/post/garou_ascension_universe.json"), "Garou Ascension (universe)")
            .scaledTarget("half", 0.5f);

    /** The chain for this frame. */
    private static ManagedPostChain chainFor(GarouAscensionScript.Space space, float spaceMix) {
        if (space == null || spaceMix <= 0) return WORLD;
        if (spaceMix < 1) return DISSOLVE;
        return space.universe() > 0 || space.web() > 0 ? UNIVERSE : SPACE;
    }

    private GarouAscensionPostChainHandler() {}

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        Vec3 camera = event.getCamera().getPosition();
        GarouAscensionCinematic.View view = GarouAscensionCinematic.view(camera, event.getPartialTick());
        if (view == null) return;

        GarouAscensionScript.Frame frame = view.frame();
        GarouAscensionScript.Stage stage = view.stage();
        Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
        // not event.getPoseStack(): at AFTER_LEVEL that holds the projection, not the camera
        Matrix4f modelView = ManagedPostChain.afterLevelViewRotation();
        Matrix4f invProjection = new Matrix4f(projection).invert();
        Matrix4f invView = new Matrix4f(modelView).invert();
        Vec3 headRel = stage.head().subtract(camera);
        GarouAscensionScript.Walk walk = frame.walk();
        Vec3 walkRel = walk == null ? Vec3.ZERO : walk.feet().subtract(camera);
        GarouAscensionScript.Gifts gifts = frame.gifts();
        // the speed lines of the fall converge on where he lands
        float[] focus = screen(new Matrix4f(projection).mul(modelView), headRel);

        // Bystanders keep their own view: world FX only, scaled by distance; no ink or space cuts.
        float world = view.worldStrength();
        float presented = view.presented() ? 1 : 0;
        GarouAscensionScript.Space space = view.presented() ? frame.space() : null;
        boolean reduced = ClientConfig.CSRC_REDUCED_FLASHES.get();
        float time = (minecraft.level.getGameTime() % 24000L + event.getPartialTick()) / 20.0f;

        logState(view, frame, camera, stage);

        ManagedPostChain chain = chainFor(space, space == null ? 0 : frame.spaceMix());
        if (!chain.isActive()) return;
        chain.process(event.getPartialTick(), effect -> {
            setMatrix(effect, "InvProjMat", invProjection);
            setMatrix(effect, "InvViewMat", invView);
            setVec3(effect, "HeadRel", headRel);
            setVec3(effect, "MoonDir", stage.moonDirection());
            setVec3(effect, "Forward", stage.forward());
            setVec2(effect, "Focus", focus[0], focus[1]);
            setFloat(effect, "SkyDark", frame.skyDark() * world);
            setFloat(effect, "Stars", frame.skyDark() * world);
            setFloat(effect, "Typhoon", frame.typhoon() * world);
            setVec3(effect, "WalkFeetRel", walkRel);
            setFloat(effect, "WalkHeight", walk == null ? 0 : walk.height());
            setFloat(effect, "WalkStride", walk == null ? 0 : walk.stride());
            setFloat(effect, "WalkVisible", walk == null ? 0 : walk.visible() * world);
            setFloat(effect, "ArrivalFlash", frame.arrivalFlash() * world);
            setFloat(effect, "Meteor", frame.meteor() * world);
            setFloat(effect, "Ink", frame.ink() * presented);
            setFloat(effect, "SpeedLines", frame.speedLines() * presented);
            setFloat(effect, "Flash", frame.flash() * world * (reduced ? 0.35f : 1));
            setFloat(effect, "Invert", reduced ? 0 : frame.invert() * presented);
            setFloat(effect, "Seed", (view.casterId() % 997) / 997.0f);
            setFloat(effect, "iTime", time);
            // the picture is the world, space, or both dissolving at a hand-over
            setFloat(effect, "SpaceMix", space == null ? 0 : frame.spaceMix());
            // the chapter's drawn panels, when the cut is on them
            GarouAscensionScript.PanelShot panelShot = view.presented() ? frame.panel() : null;
            setFloat(effect, "PanelMix", panelShot == null ? 0 : panelShot.mix());
            setFloat(effect, "PanelGrade", panelShot == null ? 0 : panelShot.grade());
            // the 3D Moon lit as it is in Garou's sky while the camera flies out to it and back
            setFloat(effect, "PanelLight", space != null && frame.beat() == GarouAscensionScript.Beat.MOON ? 1 : 0);
            setFloat(effect, "PanelBlend", panelShot == null || panelShot.next() < 0 ? 0 : panelShot.blend());
            if (panelShot != null) {
                java.util.List<GarouMoonPanels.Panel> panels = GarouMoonPanels.panels();
                GarouMoonPanels.Panel panel = panels.get(panelShot.index());
                GarouMoonPanels.Panel next = panels.get(Math.max(panelShot.next(), panelShot.index()));
                GarouMoonPanels.Panel graded = panels.get(panelShot.gradeIndex());
                setVec4(effect, "PanelRect", panel.u(), panel.v(), panel.width(), panel.height());
                setVec4(effect, "PanelCam", panelShot.centreX(), panelShot.centreY(), panelShot.height(), panel.aspect());
                setVec4(effect, "PanelRect2", next.u(), next.v(), next.width(), next.height());
                setVec4(effect, "PanelCam2", panelShot.nextCentreX(), panelShot.nextCentreY(), panelShot.nextHeight(), next.aspect());
                setVec4(effect, "PanelGradeRect", graded.u(), graded.v(), graded.width(), graded.height());
                setVec4(effect, "PanelMoon", graded.moonX(), graded.moonY(), graded.moonRadius(), graded.aspect());
            }
            // the bank of cloud at a hand-over between the world and space, and the streaks of light
            setFloat(effect, "CloudVeil", frame.veil());
            setFloat(effect, "VeilRise", frame.veilRise());
            GarouAscensionScript.Streak streak = view.presented() ? frame.streak() : null;
            setFloat(effect, "StreakVisible", streak == null ? 0 : streak.visible());
            if (streak != null) {
                setVec3(effect, "StreakFrom", streak.from());
                setVec3(effect, "StreakTo", streak.to());
                setFloat(effect, "StreakHead", streak.head());
                setFloat(effect, "StreakGod", streak.god() ? 1 : 0);
            }
            setVec3(effect, "GiftSunRel", gifts == null ? Vec3.ZERO : gifts.sun().subtract(camera));
            setVec3(effect, "GiftMoonRel", gifts == null ? Vec3.ZERO : gifts.moon().subtract(camera));
            setFloat(effect, "GiftRadius", gifts == null ? 0 : gifts.radius());
            setFloat(effect, "GiftVisible", gifts == null ? 0 : gifts.visible() * world);
            setFloat(effect, "GiftCrush", gifts == null ? 0 : gifts.crush());
            if (space != null) {
                setVec3(effect, "SpaceEye", space.eye());
                setVec3(effect, "SpaceTarget", space.target());
                setFloat(effect, "SpaceFov", space.fov());
                setVec3(effect, "SpaceUp", space.up());
                setVec3(effect, "SpaceGod", space.god());
                setFloat(effect, "SpaceGodScale", space.godScale());
                setFloat(effect, "SpaceFigure", space.figure());
                setFloat(effect, "SpacePoint", space.point());
                setFloat(effect, "MoonSky", space.moonSky());
                setFloat(effect, "SpaceUniverse", space.universe());
                setFloat(effect, "SpaceWeb", space.web());
                setFloat(effect, "SpaceGalaxy", space.galaxy());
            }
            setVec3(effect, "SpaceMoon", GarouAscensionScript.SPACE_MOON);
            setFloat(effect, "SpaceMoonRadius", GarouAscensionScript.SPACE_MOON_RADIUS);
            setVec3(effect, "SpaceSun", GarouAscensionScript.SPACE_SUN);
            setVec3(effect, "SpaceGalaxyCentre", GarouAscensionScript.SPACE_GALAXY);
            setFloat(effect, "SpaceGalaxyRadius", (float) GarouAscensionScript.SPACE_GALAXY_RADIUS);
        });
    }

    private static long lastLogged = Long.MIN_VALUE;

    /**
     * Once a second of game time, what this pass is fed, to debug.log (DEBUG level, so only the
     * development client's debug log carries it): enough to tell from a report which path the
     * shader took and where the camera was.
     */
    private static void logState(GarouAscensionCinematic.View view, GarouAscensionScript.Frame frame, Vec3 camera,
                                 GarouAscensionScript.Stage stage) {
        Minecraft minecraft = Minecraft.getInstance();
        long now = minecraft.level.getGameTime();
        if (now / 20 == lastLogged / 20) return;
        lastLogged = now;
        GarouAscensionScript.PanelShot panel = frame.panel();
        com.onepunchcrafts.OnePunchCrafts.LOGGER.debug(
                "[garou ascension] beat={} presented={} space={} panels={} panel={} mix={} grade={} ink={} skyDark={} "
                        + "camera={} head={} shotWeight={} shot={}",
                frame.beat(), view.presented(), frame.space() != null, GarouMoonPanels.panels().size(),
                panel == null ? "-" : panel.index(), panel == null ? 0 : panel.mix(), panel == null ? 0 : panel.grade(),
                frame.ink(), frame.skyDark(), camera, stage.head(), frame.shot().weight(), frame.shot().position());
    }

    /** Screen uv of a camera-relative point; the centre when it is behind the camera. */
    private static float[] screen(Matrix4f worldToClip, Vec3 relative) {
        Vector4f clip = worldToClip.transform(new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1));
        if (clip.w <= 0.05f) return new float[]{0.5f, 0.5f};
        return new float[]{Mth.clamp(clip.x / clip.w * 0.5f + 0.5f, -0.5f, 1.5f),
                Mth.clamp(clip.y / clip.w * 0.5f + 0.5f, -0.5f, 1.5f)};
    }
}
