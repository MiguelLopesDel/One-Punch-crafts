package com.onepunchcrafts.client.render;

import com.onepunchcrafts.content.GarouContent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The authored timing and framing of Garou's cosmic ascension, as pure functions of time.
 *
 * <p>The buildup runs for exactly {@link GarouContent#ASCENSION_TICKS}, the same constant the
 * server effect uses, so the cinematic cannot drift from the moment the form arrives; the
 * impact of his fall is {@link GarouContent#ASCENSION_IMPACT_TICK}, when the server opens the
 * crater. The release is not scheduled here: it starts when the server hands the form over
 * (the natural end or a skip), and everything after it is measured from that tick.
 *
 * <p>It is one camera move, without a cut. Garou lies beaten; the camera draws back and tilts up as
 * a typhoon comes down on him; it lifts off from his head and rises up the eye, through the clouds,
 * off the planet and across to the Moon. There God climbs onto it from behind, as chapter 153 draws
 * it (the drawn panels, when a resource pack supplies them, dissolve one into the next), and comes
 * down to Earth as a streak of light that the camera follows, down through the clouds, onto the land
 * where he walks up to Garou. The camera rises again, off the planet, out through the solar system,
 * the galaxy and the universe of galaxies, where lines of light join them all; it dives back to the
 * Moon ("the Moon watches"), follows Garou falling from it down through the clouds into his crater,
 * and stays with him as he stands, takes the Sun and the Moon in his hand, crushes them and takes
 * his stance.
 *
 * <p>The world and space are two renderings; the camera passes from one to the other inside a bank of
 * cloud rushing by ({@link Frame#veil()}), so the hand-over is never seen. Space lives in its own
 * frame: Earth radii, Earth at the origin.
 */
public final class GarouAscensionScript {
    public static final int BUILDUP = GarouContent.ASCENSION_TICKS;
    public static final int RELEASE_TAIL = 70;
    /** If the server never answers (lost packet, dimension change) the cinematic lets go here. */
    public static final int RELEASE_TIMEOUT = BUILDUP + 60;

    public static final int TYPHOON_AT = 50;
    public static final int LOOK_UP_AT = 95;
    /** The world camera lifts off from his head at LOOK_UP_AT and, rising, hands over to space here. */
    public static final int MOON_AT = 128;
    /** The space camera, risen off the planet, sets off for the Moon. */
    public static final int DEPART_TO = 148;
    /** The camera is on the first panel's framing; the dissolve from the 3D Moon runs to MATCH_END. */
    public static final int MATCH_AT = 176;
    public static final int MATCH_END = 186;
    /** When each panel starts dissolving in over the one before (the first, over the 3D Moon). */
    public static final int[] PANEL_AT = {MATCH_AT, 214, 244, 274};
    /** How long one panel takes to dissolve into the next. */
    static final int PANEL_BLEND = 12;
    /** The last panel dissolves back into the 3D Moon. */
    public static final int PANEL_OUT_AT = 318;
    public static final int PANEL_OUT_END = PANEL_OUT_AT + 12;
    /** Down through the clouds onto the land, following God's light down from the Moon. */
    public static final int ARRIVE_AT = 368;
    /** Down over Garou, the beam of light bursts up out of him. */
    public static final int BEAM_AT = 392;
    /** The camera rises off Garou, looking down, toward the clouds and space. */
    public static final int RISE_OUT_AT = 398;
    public static final int ZOOM_OUT_AT = 420;
    /** Up off Earth until it and the Moon are in frame. */
    public static final int LEAVE_EARTH_TO = 438;
    /** Out through the solar system past each outer planet, ending above it, looking back at the Sun. */
    public static final int[] PLANET_PASS_AT = {454, 472, 488, 502, 514};
    public static final int SOLAR_OVERVIEW_AT = 542;
    public static final int UNIVERSE_AT = 568;
    public static final int WEB_AT = 708;
    public static final int ZOOM_IN_AT = 818;
    public static final int MOON_TEXT_AT = 870;
    /** Garou leaves the Moon; the camera follows him down to Earth and into the clouds. */
    public static final int FALL_AT = 908;
    public static final int FALL_INTO_CLOUDS_AT = 940;
    public static final int IMPACT_AT = GarouContent.ASCENSION_IMPACT_TICK;
    public static final int GIFTS_AT = 988;
    public static final int CRUSH_AT = 1050;
    /** How fast the camera comes down onto the land and to him, in log of height per tick. */
    static final double DESCENT = 1 / 8.0;

    /** Without panels, the presence of light rises on the Moon instead, and points at Earth. */
    public static final int RISE_TO = MATCH_END + 40;
    public static final int POINT_AT = RISE_TO + 20;

    /**
     * Half the time of a hand-over between the world and space: both cameras look down at Garou's
     * spot from above, moving the same way, and the two renderings dissolve one into the other.
     */
    static final int VEIL_HALF = 9;
    /** Field of view of both cameras at a hand-over. */
    static final float HAND_OVER_FOV = 64;
    /**
     * The drone's view, an oblique aerial view: how far below the horizontal it looks down at Garou,
     * in the opening and at every hand-over between the world and space.
     */
    static final double DRONE_PITCH = Math.toRadians(35);
    /**
     * Where the drone stands, round from straight behind him: off to his side, square to his body, so
     * it sees him from above and the side at once, the land stretching away beyond him.
     */
    static final double DRONE_AZIMUTH = Math.toRadians(90);
    /** How far the drone is from him, along its line of sight, at the start of the opening, in blocks. */
    static final double DRONE_DISTANCE = 25;
    /** How far back the drone stands for each block (or Earth radius) of height. */
    static final double DRONE_BACK = 1 / Math.tan(DRONE_PITCH);
    /** The height of the world camera at a hand-over, in blocks, and the space camera's, in Earth radii. */
    static final double HAND_OVER_HEIGHT = 300;
    static final double HAND_OVER_ALTITUDE = 0.004;
    /**
     * Where the rise off the planet ends before setting off for the Moon: low over the planet, far
     * enough round it that the Moon stands just above the curve of the horizon, so the planet's edge
     * is in the bottom of the frame as the camera leaves it.
     */
    static final double DEPART_ALTITUDE = 0.05;
    static final double DEPART_ROUND = Math.toRadians(80);

    static final int CAMERA_HOLD = 34;
    static final int CAMERA_RETURN = 22;

    /** Vertical field of view of the 3D camera on the Moon while it is matched to a panel. */
    static final float MATCH_FOV = 30;
    /**
     * How fast the view keeps closing in at the match, per tick in log scale: the 3D camera and the
     * panel's zoom run at this same rate through the dissolve, so nothing stops when they swap.
     */
    static final double MATCH_DRIFT = 0.004;

    /** The presence walking over the land, in blocks, head to feet. */
    public static final float WALK_HEIGHT = 46.0f;
    /** The Sun and the Moon as they come down into his hand, in blocks of radius. */
    public static final float GIFT_RADIUS = 0.13f;

    /** Space layout, in Earth radii. The Moon is brought close and enlarged for the frame. */
    public static final Vec3 SPACE_MOON = new Vec3(-9.5, 2.6, -15.0);
    public static final float SPACE_MOON_RADIUS = 0.42f;
    /** Where Garou stands on Earth: the point facing the Moon. */
    public static final Vec3 SPACE_GAROU = SPACE_MOON.normalize();
    /** The presence standing on the Moon, head to feet, in Earth radii: a little over two Moon radii. */
    public static final float SPACE_FIGURE_HEIGHT = 0.9f;
    /**
     * The Sun, 2400 Earth radii away (compressed from the real 23 500), off to the side of the
     * Earth-Moon line so Garou's side of Earth is in daylight and the Moon is half lit.
     */
    public static final Vec3 SPACE_SUN = new Vec3(-0.996, 0.074, 0.033).normalize().scale(2400);
    /** The galaxy's centre and its disc radius: the Sun sits a little over halfway out. */
    public static final Vec3 SPACE_GALAXY = SPACE_SUN.add(new Vec3(-0.3, -0.25, -0.9).normalize().scale(110_000));
    public static final double SPACE_GALAXY_RADIUS = 160_000;
    /**
     * How far out the universe shot goes: past the groups of galaxies, the clusters and the
     * superclusters, to where the cosmic web itself fills the frame (galaxy radii x 25 000).
     */
    public static final double SPACE_UNIVERSE_DISTANCE = 4.0e9;
    /** Where the view drifts to while the lines spread. */
    public static final double SPACE_WEB_DISTANCE = 5.5e9;
    /** How many web cells out from our galaxy the lines reach by the end: past the frame's corners. */
    public static final float WEB_REACH = 80;

    /*
     * The planets, as the shader draws them (garou_ascension.fsh, planetAt): orbit radius and phase
     * around the Sun, from the Sun-to-Earth direction toward its side, and radius, in Earth radii,
     * for Mercury, Venus, Mars, Jupiter, Saturn, Uranus and Neptune. The outer ones are strung out
     * beyond Earth, each a little to the side, so the flight out passes them one after another.
     */
    static final double[] PLANET_ORBIT = {1359, 1976, 3092, 6454, 9313, 14136, 18504};
    static final double[] PLANET_PHASE = {2.1, -1.2, 0.3, -0.22, 0.17, -0.12, 0.09};
    static final double[] PLANET_RADIUS = {1.2, 2.9, 1.6, 34, 28, 12, 11.5};

    /*
     * The Moon in Garou's sky is the space Moon as seen from a place on Earth LAUNCH_ROUND round from
     * his spot toward the Sun: well up in the sky, and its true size from there.
     */
    /** How far round the planet, from Garou's spot toward the Sun, his sky's Moon is seen from. */
    static final double LAUNCH_ROUND = Math.toRadians(58);
    /** That place (a unit vector). */
    static final Vec3 LAUNCH = launchPoint();
    /** The Moon's height above Garou's horizon. */
    static final double MOON_ELEVATION = Math.asin(SPACE_MOON.subtract(LAUNCH).normalize().dot(LAUNCH));
    /** The Moon's angular radius in his sky (the shader's skyMoon draws it this size). */
    static final double SKY_MOON_RADIUS = Math.asin(SPACE_MOON_RADIUS / SPACE_MOON.distanceTo(LAUNCH));

    private static Vec3 launchPoint() {
        Vec3 sun = SPACE_SUN.normalize();
        Vec3 toSun = sun.subtract(SPACE_GAROU.scale(sun.dot(SPACE_GAROU))).normalize();
        return SPACE_GAROU.scale(Math.cos(LAUNCH_ROUND)).add(toSun.scale(Math.sin(LAUNCH_ROUND))).normalize();
    }

    /**
     * Without the chapter's panels the camera still flies in to the same framing of the Moon's limb
     * as the first of them draws it, and the presence of light rises there.
     */
    static final GarouMoonPanels.Panel STAND_IN_PANEL =
            new GarouMoonPanels.Panel(0.5f, 2.1f, 0.81f, 0.5f, 0.4f, 1.0f, 1.85f, 0, 0, 1, 1);

    public enum Beat { FALLEN, TYPHOON, MOON, ARRIVAL, ZOOM_OUT, UNIVERSE, WEB, ZOOM_IN, FALL, RISE, GIFTS, CRUSH, RELEASE }

    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** Where the ascension is staged: the caster's feet and the horizontal direction they faced. */
    public record Stage(Vec3 anchor, Vec3 forward) {
        public Stage {
            Vec3 flat = new Vec3(forward.x, 0, forward.z);
            forward = flat.lengthSqr() < 1.0e-6 ? new Vec3(0, 0, 1) : flat.normalize();
        }

        /** To the caster's right. */
        public Vec3 side() { return forward.cross(UP).normalize(); }
        /** Lying on his back, his head is barely off the ground. */
        public Vec3 head() { return anchor.add(0, 0.35, 0); }
        /** Standing, after he climbs out of the crater. */
        public Vec3 standingHead() { return anchor.add(0, 1.62, 0); }
        /** His right hand held out in front of him, palm up. */
        public Vec3 hand() { return anchor.add(0, 1.3, 0).add(forward.scale(0.55)).add(side().scale(0.32)); }
        public Vec3 moonDirection() {
            return forward.scale(Math.cos(MOON_ELEVATION)).add(UP.scale(Math.sin(MOON_ELEVATION)));
        }
    }

    /** A camera placement. {@code weight} blends it over the player's own camera (0 = untouched). */
    public record Shot(Vec3 position, float yaw, float pitch, float roll, float fov, float weight) {}

    /**
     * A space shot: its own camera, and what is in it. {@code god} is the presence's head when it
     * stands on the Moon ({@code godScale} its height, {@code point} how far its arm is raised);
     * {@code galaxy} fades our drawn galaxy in over the Milky Way seen from inside; {@code
     * universe} brings in the other galaxies; {@code web} is how far the lines between them have
     * spread (0..1, all joined at 1). {@code up} is the camera's up: the world's, except lifting off
     * the planet, where it starts upright on the ground below.
     */
    public record Space(Vec3 eye, Vec3 target, float fov, Vec3 god, float godScale, float figure, float point,
                        float galaxy, float universe, float web, float emerge, float moonSky, Vec3 up) {}

    /**
     * A streak of light crossing space, from {@code from} to {@code to}: its head is {@code head}
     * of the way along (0..1), and {@code god} tells God's light (white-blue) from Garou's fall
     * (violet). Visible 0..1.
     */
    public record Streak(Vec3 from, Vec3 to, float head, float visible, boolean god) {}

    /** The presence walking on the land: its feet, height, how far into its stride, and whether it is there at all. */
    public record Walk(Vec3 feet, float height, float stride, float visible) {}

    /** The Sun and the Moon coming down into Garou's hand, and how far his fist has closed on them. */
    public record Gifts(Vec3 sun, Vec3 moon, float radius, float visible, float crush) {}

    /**
     * The drawn panels on screen. {@code index} is the panel showing, dissolving into {@code next}
     * by {@code blend} (next is -1 when there is none); {@code mix} is how far the panels have
     * taken over from the 3D view; {@code grade} how far the 3D Moon and sky have taken on the
     * colours of panel {@code gradeIndex}. Each panel has its own 2D camera: the centre of the view
     * in fractions of the panel (x of its width, y of its height from the top) and the view's height
     * in panel heights. {@code bars} is how much of the letterbox stays: it slides away while the
     * panels have the screen, so they show whole.
     */
    public record PanelShot(int index, int next, float blend, float mix, float grade, int gradeIndex,
                            float centreX, float centreY, float height,
                            float nextCentreX, float nextCentreY, float nextHeight, float bars) {}

    /**
     * Everything one frame of the ascension needs; every scalar is 0..1 unless noted. {@code
     * spaceMix} is how much of the picture is space (the rest the world): it passes from one to the
     * other in a dissolve at each hand-over, where {@code veil} is the thin haze of atmosphere the
     * camera passes through, {@code veilRise} whether it is rising (1) or coming down (-1).
     */
    public record Frame(Beat beat, Shot shot, Space space, PanelShot panel, Streak streak, Walk walk, Gifts gifts,
                        float skyDark, float typhoon, float arrivalFlash, float meteor, float ink, float speedLines,
                        float flash, float invert, float moonText, float title, float veil, float veilRise,
                        float spaceMix) {}

    private GarouAscensionScript() {}

    /**
     * @param time       ticks since the ascension started (with partial tick)
     * @param releasedAt tick the form was handed over, or {@code NaN} while it is still coming
     */
    public static Frame frame(Stage stage, float time, float releasedAt) {
        return frame(stage, time, releasedAt, List.of(), 16 / 9f);
    }

    /**
     * @param panels the chapter's Moon panels from a resource pack, or empty for the 3D-only cut
     * @param aspect the screen's width over its height, which the match to a panel depends on
     */
    public static Frame frame(Stage stage, float time, float releasedAt, List<GarouMoonPanels.Panel> panels,
                              float aspect) {
        boolean usePanels = !panels.isEmpty() && panels.get(0).hasMoon();
        boolean released = !Float.isNaN(releasedAt) && time >= releasedAt;
        float sinceRelease = released ? time - releasedAt : -1;
        Beat beat = released ? Beat.RELEASE : beat(time);

        // night falls over the land, and lifts again once he stands in the crater
        float skyDark = smooth(time, 10, 60) * (1 - smooth(time, IMPACT_AT + 20, CRUSH_AT));
        // the funnel comes down until it stands on Garou, then lifts away when the presence arrives
        float typhoon = smooth(time, TYPHOON_AT, LOOK_UP_AT) * (1 - smooth(time, ARRIVE_AT - 10, ARRIVE_AT + 20));
        // the beam of light out of Garou: bursting up, then standing while the camera leaves
        float arrivalFlash = window(time, BEAM_AT, BEAM_AT + 3, ZOOM_OUT_AT + VEIL_HALF, ZOOM_OUT_AT + VEIL_HALF + 6);
        float meteor = time < IMPACT_AT ? smooth(time, FALL_INTO_CLOUDS_AT - VEIL_HALF, IMPACT_AT) : 0;
        // inked outlines over full colour on the land; space is left clean
        float ink = smooth(time, 0, 16) * (1 - window(time, MOON_AT - 2, MOON_AT, ARRIVE_AT, ARRIVE_AT + 2))
                * (1 - window(time, ZOOM_OUT_AT - 2, ZOOM_OUT_AT, FALL_INTO_CLOUDS_AT, FALL_INTO_CLOUDS_AT + 2));
        float speedLines = window(time, FALL_AT + 6, FALL_AT + 12, IMPACT_AT, IMPACT_AT + 8)
                + window(time, CRUSH_AT, CRUSH_AT + 4, BUILDUP, BUILDUP + 10);
        float moonText = window(time, MOON_TEXT_AT, MOON_TEXT_AT + 8, FALL_AT - 6, FALL_AT);
        // the impact of his fall: a white hit
        float flash = time >= IMPACT_AT ? (float) Math.exp(-(time - IMPACT_AT) * 1.4) : 0;
        float invert = 0;
        float title = 0;
        Gifts gifts = gifts(stage, time);

        // the four passes through the clouds: up off the planet, down onto it behind God's light,
        // up again, and down with Garou's fall
        float veil = 0;
        float veilRise = 1;
        for (int at : new int[]{MOON_AT, ARRIVE_AT, ZOOM_OUT_AT, FALL_INTO_CLOUDS_AT}) {
            float v = window(time, at - VEIL_HALF, at - 1, at + 1, at + VEIL_HALF);
            if (v > veil) {
                veil = v;
                veilRise = at == MOON_AT || at == ZOOM_OUT_AT ? 1 : -1;
            }
        }

        if (released) {
            float fade = 1 - smooth(sinceRelease, 20, RELEASE_TAIL - 6);
            skyDark *= fade;
            typhoon = 0;
            meteor = 0;
            gifts = null;
            veil = 0;
            ink *= 1 - smooth(sinceRelease, 6, 28);
            speedLines = 0;
            moonText = 0;
            flash = Math.max(flash, (float) Math.exp(-sinceRelease * 1.2));
            invert = sinceRelease >= 2 && sinceRelease < 5 ? 1 : 0;
            title = window(sinceRelease, 24, 30, RELEASE_TAIL - 12, RELEASE_TAIL - 2);
        }

        List<GarouMoonPanels.Panel> drawn = usePanels ? panels : List.of();
        float spaceMix = released ? 0 : spaceMix(time);
        Space space = spaceMix > 0 ? space(time, drawn, aspect) : null;
        PanelShot panel = !released && usePanels ? panelShot(panels, time, aspect) : null;
        Streak streak = released ? null : streak(time);
        return new Frame(beat, shot(stage, time, sinceRelease), space, panel, streak,
                released ? null : walk(stage, time), gifts, skyDark, typhoon, arrivalFlash, meteor, ink,
                Math.min(1, speedLines), flash, invert, moonText, title, veil, veilRise, spaceMix);
    }

    /** How much of the picture is space: 0 in the world, 1 out in space, dissolving at each hand-over. */
    static float spaceMix(float time) {
        if (time < ARRIVE_AT - VEIL_HALF) return smooth(time, MOON_AT - VEIL_HALF, MOON_AT + VEIL_HALF);
        if (time < ZOOM_OUT_AT - VEIL_HALF) return 1 - smooth(time, ARRIVE_AT - VEIL_HALF, ARRIVE_AT + VEIL_HALF);
        if (time < FALL_INTO_CLOUDS_AT - VEIL_HALF) return smooth(time, ZOOM_OUT_AT - VEIL_HALF, ZOOM_OUT_AT + VEIL_HALF);
        return 1 - smooth(time, FALL_INTO_CLOUDS_AT - VEIL_HALF, FALL_INTO_CLOUDS_AT + VEIL_HALF);
    }

    public static boolean finished(float time, float releasedAt) {
        return Float.isNaN(releasedAt) ? time > RELEASE_TIMEOUT : time > releasedAt + RELEASE_TAIL;
    }

    static Beat beat(float time) {
        if (time < TYPHOON_AT) return Beat.FALLEN;
        if (time < MOON_AT) return Beat.TYPHOON;
        if (time < ARRIVE_AT) return Beat.MOON;
        if (time < ZOOM_OUT_AT) return Beat.ARRIVAL;
        if (time < UNIVERSE_AT) return Beat.ZOOM_OUT;
        if (time < WEB_AT) return Beat.UNIVERSE;
        if (time < ZOOM_IN_AT) return Beat.WEB;
        if (time < FALL_AT) return Beat.ZOOM_IN;
        if (time < IMPACT_AT) return Beat.FALL;
        if (time < GIFTS_AT) return Beat.RISE;
        if (time < CRUSH_AT) return Beat.GIFTS;
        return Beat.CRUSH;
    }

    /**
     * The presence walking on the land. The camera now goes from the Moon straight down to Garou, so
     * it never walks up to him: kept for the shader's picture slot, never on screen.
     */
    static Walk walk(Stage stage, float time) {
        return null;
    }

    /**
     * The Sun and the Moon, small enough to hold, drifting down out of the sky into his open
     * hand side by side; then his fist closes and they are gone. Null outside that stretch.
     */
    static Gifts gifts(Stage stage, float time) {
        if (time < GIFTS_AT || time >= BUILDUP + 6) return null;
        float descent = smooth(time, GIFTS_AT, CRUSH_AT - 6);
        Vec3 hand = stage.hand().add(0, GIFT_RADIUS * 1.2, 0);
        Vec3 apart = stage.side().scale(GIFT_RADIUS * 1.4);
        Vec3 high = hand.add(0, 18, 0).add(stage.forward().scale(6));
        Vec3 sun = high.add(apart.scale(3)).lerp(hand.add(apart), descent);
        Vec3 moon = high.subtract(apart.scale(3)).lerp(hand.subtract(apart), descent);
        float crush = smooth(time, CRUSH_AT + 6, BUILDUP - 2);
        return new Gifts(sun, moon, GIFT_RADIUS, smooth(time, GIFTS_AT, GIFTS_AT + 10), crush);
    }

    // ---------------------------------------------------------------- the chapter's panels

    /** A view on a panel: centre (fractions of its width and height) and height (panel heights). */
    record PanelView(float x, float y, float height) {}

    /**
     * The whole panel on screen: filling it when the panel is about as wide as the screen (a sliver
     * off the long side), or its full height centred when it is much taller, with its own sky
     * filling the sides.
     */
    static PanelView baseView(GarouMoonPanels.Panel panel, float aspect) {
        boolean cover = panel.aspect() >= aspect * 0.75f;
        return new PanelView(0.5f, 0.5f, cover ? Math.min(1, panel.aspect() / aspect) : 1);
    }

    /**
     * The base view zoomed in by {@code zoom} toward the point (x, y) of the panel, and pulled
     * {@code keepInside} (0..1) of the way back inside the panel where it covers the screen.
     */
    static PanelView zoomed(GarouMoonPanels.Panel panel, float aspect, float zoom, float x, float y, float keepInside) {
        PanelView base = baseView(panel, aspect);
        float a = panel.aspect();
        // work in panel heights, so both axes share a unit
        float cx = x * a + (base.x() * a - x * a) / zoom;
        float cy = y + (base.y() - y) / zoom;
        float height = base.height() / zoom;
        float halfWidth = aspect * height / 2;
        float insideX = a >= 2 * halfWidth ? Mth.clamp(cx, halfWidth, a - halfWidth) : a / 2;
        float insideY = height <= 1 ? Mth.clamp(cy, height / 2, 1 - height / 2) : 0.5f;
        cx = Mth.lerp(keepInside, cx, insideX);
        cy = Mth.lerp(keepInside, cy, insideY);
        return new PanelView(cx / a, cy, height);
    }

    /** Where a panel's drawn Moon sits on screen under a view: centre x, centre y and radius (screen heights). */
    static double[] moonOnScreen(GarouMoonPanels.Panel panel, PanelView view, float aspect) {
        float a = panel.aspect();
        double radius = panel.moonRadius() * a;   // in panel heights
        return new double[]{0.5 + (panel.moonX() - view.x()) * a / (aspect * view.height()),
                0.5 - (panel.moonY() - view.y()) / view.height(), radius / view.height()};
    }

    /**
     * The view of a panel that puts its drawn Moon exactly where another view puts another panel's:
     * same centre on screen, same size. Dissolving between two panels under these views, the Moon
     * stays put and only what is on it changes.
     */
    static PanelView matchedView(GarouMoonPanels.Panel panel, double[] screenMoon, float aspect) {
        float a = panel.aspect();
        double radius = panel.moonRadius() * a;
        double height = radius / screenMoon[2];
        double cx = panel.moonX() * a - (screenMoon[0] - 0.5) * aspect * height;
        double cy = panel.moonY() + (screenMoon[1] - 0.5) * height;
        return new PanelView((float) (cx / a), (float) cy, (float) height);
    }

    /** Blends two views of the same panel. */
    static PanelView mixViews(PanelView from, PanelView to, float w) {
        return new PanelView(Mth.lerp(w, from.x(), to.x()), Mth.lerp(w, from.y(), to.y()),
                (float) Math.exp(Mth.lerp(w, Math.log(from.height()), Math.log(to.height()))));
    }

    /**
     * Panel i's own 2D camera at time t, before any matching: the first closes in on the Moon's
     * centre at the 3D camera's rate, the others drift toward their focus.
     */
    static PanelView ownView(List<GarouMoonPanels.Panel> panels, int i, float time, float aspect) {
        GarouMoonPanels.Panel panel = panels.get(i);
        if (i == 0) {
            float zoom = (float) Math.exp(MATCH_DRIFT * Math.max(time - MATCH_AT, 0));
            return zoomed(panel, aspect, zoom, panel.moonX(), panel.moonY(), smooth(time, MATCH_END, MATCH_END + 20));
        }
        float start = PANEL_AT[i];
        float end = i + 1 < Math.min(panels.size(), PANEL_AT.length) ? PANEL_AT[i + 1] + PANEL_BLEND : PANEL_OUT_AT;
        float progress = Mth.clamp((time - start) / (end - start), 0, 1);
        float zoom = 1 + (panel.zoom() - 1) * (progress * (2 - progress));
        return zoomed(panel, aspect, zoom, panel.focusX(), panel.focusY(), 1);
    }

    /**
     * Panel i's 2D camera at time t: it comes in matched to the panel before it (the Moon where that
     * one had it), and eases onto its own view as the next part of the move.
     */
    static PanelView panelView(List<GarouMoonPanels.Panel> panels, int i, float time, float aspect) {
        PanelView own = ownView(panels, i, time, aspect);
        if (i == 0) return own;
        float start = PANEL_AT[i];
        GarouMoonPanels.Panel before = panels.get(i - 1);
        GarouMoonPanels.Panel panel = panels.get(i);
        if (!before.hasMoon() || !panel.hasMoon()) return own;
        PanelView beforeView = panelView(panels, i - 1, start, aspect);
        PanelView matched = matchedView(panel, moonOnScreen(before, beforeView, aspect), aspect);
        // hold the match through the dissolve, then glide onto its own framing
        return mixViews(matched, own, smooth(time, start + PANEL_BLEND, start + PANEL_BLEND + 26));
    }

    /** Which panels are up, the dissolves, the colour turn and the 2D cameras. Null outside the panels. */
    static PanelShot panelShot(List<GarouMoonPanels.Panel> panels, float time, float aspect) {
        if (time < MOON_AT || time >= PANEL_OUT_END + 30) return null;
        int count = Math.min(panels.size(), PANEL_AT.length);
        int index = 0;
        while (index + 1 < count && time >= PANEL_AT[index + 1] + PANEL_BLEND) index++;
        int next = index + 1 < count && time >= PANEL_AT[index + 1] ? index + 1 : -1;
        float blend = next < 0 ? 0 : smooth(time, PANEL_AT[next], PANEL_AT[next] + PANEL_BLEND);
        PanelView view = panelView(panels, index, Math.min(time, PANEL_OUT_AT), aspect);
        PanelView nextView = next < 0 ? view : panelView(panels, next, time, aspect);
        int last = count - 1;
        boolean leaving = time >= PANEL_OUT_AT - 20;
        float mix = smooth(time, MATCH_AT, MATCH_END) * (1 - smooth(time, PANEL_OUT_AT, PANEL_OUT_END));
        // the 3D view takes on the colours of the panel it meets: the first on the way in, the last on the way out
        float grade = leaving ? 1 - smooth(time, PANEL_OUT_END + 4, PANEL_OUT_END + 26) : smooth(time, MOON_AT + 14, MATCH_AT);
        float bars = 1 - smooth(time, MATCH_END, MATCH_END + 15) * (1 - smooth(time, PANEL_OUT_AT - 14, PANEL_OUT_AT));
        return new PanelShot(index, next, blend, mix, grade, leaving ? last : 0, view.x(), view.y(), view.height(),
                nextView.x(), nextView.y(), nextView.height(), bars);
    }

    /** The direction, in a camera's frame (x right, y up, z ahead), through a point of the screen (0..1, y up). */
    static Vec3 screenRay(double sx, double sy, float aspect) {
        double tan = Math.tan(Math.toRadians(MATCH_FOV) / 2);
        return new Vec3((2 * sx - 1) * tan * aspect, (2 * sy - 1) * tan, 1).normalize();
    }

    /**
     * The 3D camera that shows the Moon exactly as a panel draws it under a view. It looks level
     * toward the Moon from Earth's side (ahead); a sphere seen at distance d fills a cone of half-angle
     * asin(R / d) around the ray to its centre, so the camera turns until the Moon's centre lies on the
     * ray through the drawn Moon's centre, at the distance whose cone reaches the ray through the top
     * of the drawn Moon. Holds the two rays (camera frame) and that distance.
     */
    record Match(Vec3 centreRay, Vec3 topRay, double distance) {}

    static Match match(GarouMoonPanels.Panel panel, PanelView view, float aspect) {
        double[] moon = moonOnScreen(panel, view, aspect);
        Vec3 centreRay = screenRay(moon[0], moon[1], aspect);
        Vec3 topRay = screenRay(moon[0], moon[1] + moon[2], aspect);
        double angle = Math.acos(Mth.clamp(centreRay.dot(topRay), -1, 1));
        return new Match(centreRay, topRay, SPACE_MOON_RADIUS / Math.sin(angle));
    }

    /** Level toward the Moon from Earth's side. */
    static Vec3 ahead() { return new Vec3(SPACE_MOON.x, 0, SPACE_MOON.z).normalize(); }

    /**
     * The direction on the ground at Garou's spot that his forward maps to in space: away from the
     * Sun, so the drone, behind him, has the Sun at its back and he is lit.
     */
    static Vec3 groundForward() {
        Vec3 sun = SPACE_SUN.normalize();
        return sun.subtract(SPACE_GAROU.scale(sun.dot(SPACE_GAROU))).normalize().scale(-1);
    }

    /** The space camera as the drone above Garou's spot at an altitude (Earth radii), looking down at it. */
    static Space overGarou(double altitude, float fov) {
        Vec3 eye = SPACE_GAROU.scale(1 + altitude).subtract(groundForward().scale(altitude * DRONE_BACK));
        return looking(eye, SPACE_GAROU.subtract(eye).normalize(), SPACE_GAROU, fov);
    }

    /** A space camera looking along a heading, its up turned toward a hint. */
    static Space looking(Vec3 eye, Vec3 heading, Vec3 upHint, float fov) {
        Vec3 right = heading.cross(upHint);
        if (right.lengthSqr() < 1.0e-8) right = heading.cross(groundForward());
        right = right.normalize();
        Vec3 up = right.cross(heading).normalize();
        return new Space(eye, eye.add(heading), fov, Vec3.ZERO, 0, 0, 0, 0, 0, 0, 0, 0, up);
    }

    /**
     * Rising off the planet, from the hand-over: on along the drone's line of sight, pulling away
     * from Garou's spot faster and faster without turning, drifting back toward the daylit side as
     * the planet's curve comes into view; then tilting up from the planet to the Moon.
     */
    static Space riseOffPlanet(float time) {
        float start = MOON_AT - VEIL_HALF;
        float u = Mth.clamp((time - start) / (DEPART_TO - start), 0, 1);
        // in log scale: climbing at the world camera's rate through the hand-over (its height grows as
        // a power of time there), then faster, to DEPART_ALTITUDE at DEPART_TO
        double dt = Math.min(time, DEPART_TO) - MOON_AT;
        double rate = 2.2 / (MOON_AT - LOOK_UP_AT);
        double span = DEPART_TO - MOON_AT;
        double extra = (Math.log(DEPART_ALTITUDE / HAND_OVER_ALTITUDE) - rate * span) / (span * span);
        double altitude = HAND_OVER_ALTITUDE * Math.exp(rate * dt + (dt > 0 ? extra * dt * dt : 0));
        Vec3 radial = slerp(SPACE_GAROU, liftOff(), smooth(u, 0.5f, 1));
        Vec3 back = groundForward().subtract(radial.scale(groundForward().dot(radial))).normalize();
        Vec3 eye = radial.scale(1 + altitude).subtract(back.scale(altitude * DRONE_BACK));
        // looking the way the drone looked at the hand-over (no turning while it pulls away), then up
        // from the planet to the Moon
        Space drone = overGarou(HAND_OVER_ALTITUDE, HAND_OVER_FOV);
        Vec3 down = drone.target().subtract(drone.eye()).normalize();
        Vec3 toMoon = SPACE_MOON.subtract(eye).normalize();
        Vec3 heading = slerp(down, toMoon, smooth(u, 0.45f, 1));
        return looking(eye, heading, radial, Mth.lerp(smooth(u, 0.3f, 1), HAND_OVER_FOV, 68));
    }

    /**
     * Where the rise off the planet drifts to: round from Garou's spot toward the Sun (behind the
     * drone), far enough that the Moon stands just above the curve of the horizon.
     */
    static Vec3 liftOff() {
        Vec3 sun = SPACE_SUN.normalize();
        Vec3 round = sun.subtract(SPACE_GAROU.scale(sun.dot(SPACE_GAROU))).normalize();
        return SPACE_GAROU.scale(Math.cos(DEPART_ROUND)).add(round.scale(Math.sin(DEPART_ROUND))).normalize();
    }


    /**
     * Up off the planet and across to the Moon, onto the first panel's framing. The camera comes out
     * of the clouds just above Earth looking at the Moon, high in its sky, the curve of the planet
     * below; it crosses the distance (fast at first, as the planet falls away, slowing as the Moon
     * fills the view) and turns onto the panel's framing, the top of the Moon held where the panel
     * draws it so it never leaves the frame; at the match it keeps closing in at MATCH_DRIFT through
     * the dissolve.
     */
    static Space approach(GarouMoonPanels.Panel first, float time, float aspect) {
        Match m = match(first, zoomed(first, aspect, 1, first.moonX(), first.moonY(), 0), aspect);
        if (time < DEPART_TO) return riseOffPlanet(time);
        float t = Math.min(time, MATCH_END);
        double span = MATCH_AT - DEPART_TO;
        Space rise = riseOffPlanet(DEPART_TO);
        Vec3 start = rise.eye();
        double logDistance;
        if (t < MATCH_AT) {
            double startLog = Math.log(SPACE_MOON.distanceTo(start) / m.distance());
            // set off at the speed the rise had, a cubic Hermite down to closing in at MATCH_DRIFT
            double before = riseOffPlanet(DEPART_TO - 1).eye().distanceTo(SPACE_MOON);
            double startSpeed = Math.log(before / SPACE_MOON.distanceTo(start)) * span;
            double q = (t - DEPART_TO) / span;
            double q2 = q * q;
            double q3 = q2 * q;
            logDistance = (2 * q3 - 3 * q2 + 1) * startLog + (q3 - 2 * q2 + q) * -startSpeed
                    + (q3 - q2) * -(MATCH_DRIFT * span);
        } else {
            logDistance = -MATCH_DRIFT * (t - MATCH_AT);
        }
        double distance = m.distance() * Math.exp(logDistance);
        float q = (float) ((t - DEPART_TO) / span);

        // the camera's own heading: at the Moon from where the rise left it, turning level; upright on
        // the planet it leaves (which stays at the bottom of the frame), then on the Moon's frame
        Vec3 fromStart = SPACE_MOON.subtract(start).normalize();
        Vec3 forward = fromStart.lerp(ahead(), smooth(q, 0.1f, 0.7f)).normalize();
        Vec3 upright = slerp(start.normalize(), UP, smooth(q, 0.1f, 0.7f));
        Vec3 right = forward.cross(upright).normalize();
        Vec3 up = right.cross(forward);
        // the Moon centred, then turned onto the panel's framing with its top held in place
        double radius = Math.asin(Math.min(1, SPACE_MOON_RADIUS / distance));
        Vec3 down = m.centreRay().subtract(m.topRay().scale(m.centreRay().dot(m.topRay()))).normalize();
        Vec3 held = m.topRay().scale(Math.cos(radius)).add(down.scale(Math.sin(radius))).normalize();
        Vec3 ray = new Vec3(0, 0, 1).lerp(held, smooth(q, 0.35f, 0.8f)).normalize();
        Vec3 toMoon = right.scale(ray.x).add(up.scale(ray.y)).add(forward.scale(ray.z)).normalize();
        Vec3 eye = SPACE_MOON.subtract(toMoon.scale(distance));
        float fov = Mth.lerp(smooth(q, 0.0f, 0.85f), rise.fov(), MATCH_FOV);
        return new Space(eye, eye.add(forward), fov, Vec3.ZERO, 0, 0, 0, 0, 0, 0, 0, 0, up);
    }

    /** The 3D camera matched to the last panel as it stands when the panels end. */
    static Space leaveMatch(List<GarouMoonPanels.Panel> panels, float aspect) {
        int last = Math.min(panels.size(), PANEL_AT.length) - 1;
        GarouMoonPanels.Panel panel = panels.get(last);
        PanelView view = last == 0 ? ownView(panels, 0, PANEL_OUT_AT, aspect) : panelView(panels, last, PANEL_OUT_AT, aspect);
        if (!panel.hasMoon()) {
            panel = STAND_IN_PANEL;
            view = zoomed(panel, aspect, 1, panel.moonX(), panel.moonY(), 1);
        }
        Match m = match(panel, view, aspect);
        Vec3 forward = ahead();
        Vec3 right = forward.cross(UP).normalize();
        Vec3 toMoon = right.scale(m.centreRay().x).add(UP.scale(m.centreRay().y)).add(forward.scale(m.centreRay().z));
        Vec3 eye = SPACE_MOON.subtract(toMoon.scale(m.distance()));
        return new Space(eye, eye.add(forward), MATCH_FOV, Vec3.ZERO, 0, 0, 0, 0, 0, 0, 0, 0, UP);
    }

    /**
     * Turns a heading toward another about the vertical, the long way round when they are opposite,
     * so a camera swinging round never flips: {@code w} 0..1.
     */
    static Vec3 swing(Vec3 from, Vec3 to, float w) {
        double a0 = Math.atan2(from.z, from.x);
        double a1 = Math.atan2(to.z, to.x);
        double delta = Mth.wrapDegrees(Math.toDegrees(a1 - a0));
        double a = a0 + Math.toRadians(delta) * w;
        double flat = Mth.lerp(w, Math.hypot(from.x, from.z), Math.hypot(to.x, to.z));
        double y = Mth.lerp(w, from.y, to.y);
        return new Vec3(Math.cos(a) * flat, y, Math.sin(a) * flat).normalize();
    }

    /**
     * Following a streak of light from the Moon down to Earth: from where {@code start} is, the
     * camera swings round after the streak's head, rides along just behind it, and dives with it at
     * the planet until the clouds take the view.
     */
    static Space chaseToEarth(Space start, float time, float from, float to, Streak streak) {
        float p = smooth(time, from, to);
        Vec3 head = streak.from().lerp(streak.to(), Math.min(streak.head(), 0.97f));
        Vec3 down = streak.to().subtract(streak.from()).normalize();
        Vec3 side = down.cross(UP).normalize();
        // behind and beside the head, always a little to the side of the streak rather than inside it
        double back = Mth.lerp(smooth(p, 0.3f, 1f), 2.2, 0.15);
        Vec3 chase = head.subtract(down.scale(back)).add(side.scale(0.12 + back * 0.35)).add(UP.scale(0.04 + back * 0.15));
        Vec3 startForward = start.target().subtract(start.eye()).normalize();
        Vec3 heading = slerp(startForward, down, smooth(p, 0.0f, 0.45f));
        Vec3 eye = start.eye().lerp(chase, smooth(p, 0.1f, 0.55f));
        Space chasing = looking(eye, heading, UP, Mth.lerp(smooth(p, 0.0f, 0.45f), start.fov(), 62));
        // and as the planet comes up, onto the hand-over: straight above the spot, looking down,
        // still descending (the world camera picks up the same view and goes on down)
        float settle = smooth(time, to - 26, to);
        if (settle <= 0) return chasing;
        // (the hand-over is at `to`: there both cameras are at the hand-over height, descending alike)
        double altitude = HAND_OVER_ALTITUDE * Math.exp(-(time - to) * DESCENT);
        Space above = overGarou(altitude, HAND_OVER_FOV);
        Vec3 aboveHeading = above.target().subtract(above.eye()).normalize();
        Vec3 h = slerp(heading, aboveHeading, settle);
        Vec3 upHint = slerp(UP, SPACE_GAROU, settle);
        return looking(chasing.eye().lerp(above.eye(), settle), h, upHint, Mth.lerp(settle, chasing.fov(), HAND_OVER_FOV));
    }

    /** God's light coming down from the Moon after the panels, and Garou's fall from it. */
    static Streak streak(float time) {
        Vec3 moonFace = SPACE_MOON.add(SPACE_MOON.normalize().scale(-SPACE_MOON_RADIUS));
        Vec3 ground = SPACE_GAROU.scale(1.002);
        if (time >= PANEL_OUT_END && time < ARRIVE_AT + VEIL_HALF) {
            float head = (float) Math.pow(smooth(time, PANEL_OUT_END + 2, ARRIVE_AT), 1.4);
            return new Streak(SPACE_MOON.add(UP.scale(SPACE_MOON_RADIUS)), ground, head,
                    smooth(time, PANEL_OUT_END, PANEL_OUT_END + 4), true);
        }
        if (time >= FALL_AT && time < FALL_INTO_CLOUDS_AT + VEIL_HALF) {
            float head = (float) Math.pow(smooth(time, FALL_AT + 2, FALL_INTO_CLOUDS_AT), 1.4);
            return new Streak(moonFace, ground, head, smooth(time, FALL_AT, FALL_AT + 4), false);
        }
        return null;
    }

    /** The space shots, or null while the camera is in the world. */
    static Space space(float time, List<GarouMoonPanels.Panel> panels, float aspect) {
        if (time >= MOON_AT - VEIL_HALF && time < ARRIVE_AT + VEIL_HALF) return moonFlight(time, panels, aspect);
        if (time >= ZOOM_OUT_AT - VEIL_HALF && time < FALL_INTO_CLOUDS_AT + VEIL_HALF) return cosmos(time);
        return null;
    }

    /**
     * The whole time the camera is out at the Moon: the flight up to it, the panels (or, without
     * them, the presence of light rising on it), the way back out of the panels to the 3D Moon, and
     * the dive back down to Earth after God's light.
     */
    static Space moonFlight(float time, List<GarouMoonPanels.Panel> panels, float aspect) {
        boolean drawn = !panels.isEmpty();
        GarouMoonPanels.Panel first = drawn ? panels.get(0) : STAND_IN_PANEL;
        if (time < PANEL_OUT_END) {
            if (drawn) return time < PANEL_OUT_AT ? approach(first, time, aspect) : leaveMatch(panels, aspect);
            // without panels: the flight in, and the presence of light rising on the limb, pointing at Earth
            Space flight = approach(first, time, aspect);
            float rise = smooth(time, MATCH_END, RISE_TO);
            Vec3 top = SPACE_MOON.add(UP.scale(SPACE_MOON_RADIUS));
            Vec3 feet = top.subtract(UP.scale(SPACE_FIGURE_HEIGHT * (1 - rise)));
            return new Space(flight.eye(), flight.target(), flight.fov(), feet.add(UP.scale(SPACE_FIGURE_HEIGHT * 0.93)),
                    SPACE_FIGURE_HEIGHT, 1, smooth(time, POINT_AT, POINT_AT + 14), 0, 0, 0, rise,
                    smooth(time, DEPART_TO, MATCH_AT), flight.up());
        }
        Space leave = drawn ? leaveMatch(panels, aspect) : approach(first, PANEL_OUT_END, aspect);
        Streak light = streak(time);
        if (light == null) light = new Streak(SPACE_MOON, SPACE_GAROU, 1, 1, true);
        return chaseToEarth(leave, time, PANEL_OUT_END, ARRIVE_AT, light);
    }

    /**
     * The pull-out and the fall back in: up off Earth; out through the solar system past Mars,
     * Jupiter, Saturn, Uranus and Neptune; above it all, looking back at the Sun; out until our
     * galaxy fills the frame; out among the other galaxies, slowly while they appear one by one,
     * then through the groups, clusters and superclusters; a drift while the lines spread; the dive
     * back in to the Moon; and after Garou as he falls from it, down to Earth.
     */
    static Space cosmos(float time) {
        Vec3 sun = SPACE_SUN;
        Vec3 galaxy = SPACE_GALAXY;
        Vec3 aboveGalaxy = new Vec3(0.25, 1.0, 0.15).normalize();
        // the other galaxies, appearing one by one from just before our own is left behind
        float universe = Mth.clamp((time - (UNIVERSE_AT - 30)) / 90f, 0, 1) * (1 - smooth(time, ZOOM_IN_AT + 30, ZOOM_IN_AT + 50));
        // the joining starts slow and runs faster and faster until every galaxy is linked
        float web = smooth(time, WEB_AT, ZOOM_IN_AT - 6);
        if (time < SOLAR_OVERVIEW_AT) return solarFlight(time, universe, web);
        if (time < UNIVERSE_AT) {
            // out from above the solar system until the galaxy fills the frame
            float p = smooth(time, SOLAR_OVERVIEW_AT, UNIVERSE_AT);
            Vec3 overview = solarOverview();
            double from = overview.distanceTo(sun);
            double distance = from * Math.pow(2.6e5 / from, p);
            Vec3 target = sun.lerp(galaxy, smooth(p, 0.2f, 0.9f));
            Vec3 direction = overview.subtract(sun).normalize().lerp(aboveGalaxy, smooth(p, 0.1f, 0.8f)).normalize();
            return new Space(target.add(direction.scale(distance)), target, 55, Vec3.ZERO, 0, 0, 0,
                    smooth(p, 0.35f, 0.8f), universe, web, 0, 0, UP);
        }
        if (time < ZOOM_IN_AT) {
            // further out: slowly while the nearest galaxies appear, then on through the groups,
            // the clusters and the superclusters; then a slow drift and turn while the lines spread
            float x = Mth.clamp((time - UNIVERSE_AT) / (float) (WEB_AT - UNIVERSE_AT), 0, 1);
            double distance = 2.6e5 * Math.pow(SPACE_UNIVERSE_DISTANCE / 2.6e5, universeZoom(x));
            if (time > WEB_AT) distance = SPACE_UNIVERSE_DISTANCE
                    * Math.pow(SPACE_WEB_DISTANCE / SPACE_UNIVERSE_DISTANCE, smooth(time, WEB_AT, ZOOM_IN_AT));
            return new Space(galaxy.add(universeTurn(aboveGalaxy, time).scale(distance)), galaxy, 58, Vec3.ZERO, 0, 0, 0, 1,
                    universe, web, 0, 0, UP);
        }
        Space dive = diveToMoon(Math.min(time, FALL_AT), universe);
        if (time < FALL_AT) return dive;
        // after Garou as he leaves the Moon, all the way down to the clouds
        Streak fall = streak(time);
        if (fall == null) fall = new Streak(SPACE_MOON, SPACE_GAROU, 1, 1, false);
        return chaseToEarth(dive, time, FALL_AT, FALL_INTO_CLOUDS_AT, fall);
    }

    /** Back in: from the universe to our galaxy, the Sun, and close on the Moon's face. */
    static Space diveToMoon(float time, float universe) {
        Vec3 aboveGalaxy = new Vec3(0.25, 1.0, 0.15).normalize();
        float p = smooth(time, ZOOM_IN_AT, FALL_AT - 4);
        double distance = SPACE_WEB_DISTANCE * Math.pow(1.6 / SPACE_WEB_DISTANCE, p);
        Vec3 target = SPACE_GALAXY.lerp(SPACE_SUN, smooth(p, 0.3f, 0.6f)).lerp(SPACE_MOON, smooth(p, 0.6f, 0.88f));
        Vec3 fromEarth = SPACE_MOON.normalize().scale(-1);
        Vec3 direction = universeTurn(aboveGalaxy, time).lerp(fromEarth.add(UP.scale(0.15)).normalize(), smooth(p, 0.45f, 0.9f)).normalize();
        return new Space(target.add(direction.scale(distance)), target, 50, Vec3.ZERO, 0, 0, 0,
                1 - smooth(p, 0.3f, 0.5f), universe, 1, 0, 0, UP);
    }

    /**
     * How far through the orders of scale the universe shot is, 0..1, at x of its time: slow at
     * first, while the nearest galaxies appear one by one, then quicker through the larger scales,
     * easing into the drift at the end.
     */
    static float universeZoom(float x) {
        // the first 35% of the time covers a quarter of the way, speeding up from rest; the rest
        // carries on at the same speed and eases into the drift (a cubic Hermite from that speed to 0)
        final float slowTime = 0.35f;
        final float slowShare = 0.25f;
        if (x < slowTime) {
            float u = x / slowTime;
            return slowShare * u * u;
        }
        float u = (x - slowTime) / (1 - slowTime);
        float speed = 2 * slowShare * (1 - slowTime) / (slowTime * (1 - slowShare));
        float h = (u * u * u - 2 * u * u + u) * speed + (-2 * u * u * u + 3 * u * u);
        return slowShare + (1 - slowShare) * h;
    }

    /** Where planet i is, mirroring the shader's planetAt. */
    static Vec3 planetAt(int i) {
        Vec3 fromSun = SPACE_SUN.scale(-1).normalize();
        Vec3 side = UP.cross(fromSun).normalize();
        return SPACE_SUN.add(fromSun.scale(Math.cos(PLANET_PHASE[i])).add(side.scale(Math.sin(PLANET_PHASE[i])))
                .scale(PLANET_ORBIT[i]));
    }

    /** Above the solar system, past Neptune's orbit, looking back at the Sun with every orbit in frame. */
    static Vec3 solarOverview() {
        Vec3 fromSun = SPACE_SUN.scale(-1).normalize();
        return SPACE_SUN.add(fromSun.scale(26000)).add(UP.scale(24000));
    }

    /** Where the flight passes planet i: beside it on the inside of the line, a little above, a few radii out. */
    static Vec3 planetPass(int i) {
        Vec3 planet = planetAt(i);
        Vec3 fromSun = SPACE_SUN.scale(-1).normalize();
        Vec3 alongLine = SPACE_SUN.add(fromSun.scale(planet.subtract(SPACE_SUN).dot(fromSun)));
        Vec3 inward = alongLine.subtract(planet).normalize();
        return planet.add(inward.scale(PLANET_RADIUS[i] * 6)).add(UP.scale(PLANET_RADIUS[i] * 1.8));
    }

    /** Off Garou's spot: straight up from it at first, then rising off the line to the Moon so it is not in the way. */
    static Vec3 leaveEarthDirection(float p) {
        Vec3 offLine = UP.subtract(SPACE_GAROU.scale(UP.dot(SPACE_GAROU))).normalize();
        return SPACE_GAROU.lerp(offLine, 0.6 * smooth(p, 0.65f, 1f)).normalize();
    }

    /**
     * Up off Earth (coming out of the clouds over Garou's spot, looking down at it), then out through
     * the solar system: a curve through a pass beside each outer planet, looking at the one ahead, and
     * on to the overview above it all.
     */
    static Space solarFlight(float time, float universe, float web) {
        // where the climb off Earth ends (25 Earth radii up, the drone's way back)
        Vec3 earthView = leaveEarthDirection(1).scale(26).subtract(groundForward().scale(25 * DRONE_BACK));
        if (time < LEAVE_EARTH_TO) {
            // up off Garou's spot until Earth and the Moon are in frame, side by side
            // from the hand-over: straight above Garou's spot looking down at it, rising faster and
            // faster until Earth and the Moon are in frame together
            float p = Mth.clamp((time - (ZOOM_OUT_AT - VEIL_HALF)) / (LEAVE_EARTH_TO - (ZOOM_OUT_AT - VEIL_HALF)), 0, 1);
            // in log scale: climbing at the world camera's rate through the hand-over, then faster
            double dt = time - ZOOM_OUT_AT;
            double rate = 2.4 / (ZOOM_OUT_AT - RISE_OUT_AT);
            double span = LEAVE_EARTH_TO - ZOOM_OUT_AT;
            double extra = (Math.log(25 / HAND_OVER_ALTITUDE) - rate * span) / (span * span);
            double distance = HAND_OVER_ALTITUDE * Math.exp(rate * dt + (dt > 0 ? extra * dt * dt : 0));
            Vec3 eye = leaveEarthDirection(p).scale(1 + distance).subtract(groundForward().scale(distance * DRONE_BACK));
            // looking at Garou's spot at the drone's angle at first, then at the whole planet
            // (from far enough out the spot and the planet's centre are the same direction)
            Vec3 target = SPACE_GAROU;
            Vec3 upHint = slerp(SPACE_GAROU, UP, smooth(p, 0.5f, 1f));
            Space s = looking(eye, target.subtract(eye).normalize(), upHint, Mth.lerp(smooth(p, 0, 1), HAND_OVER_FOV, 60));
            return new Space(s.eye(), s.target(), s.fov(), Vec3.ZERO, 0, 0, 0, 0, universe, web, 0, 0, s.up());
        }
        // waypoints: Earth's view, a pass by each outer planet, the overview
        int outer = PLANET_PASS_AT.length;
        Vec3[] points = new Vec3[outer + 2];
        Vec3[] looks = new Vec3[outer + 2];
        float[] times = new float[outer + 2];
        points[0] = earthView;
        // where the climb off Earth leaves the view: on Garou's spot
        looks[0] = SPACE_GAROU;
        times[0] = LEAVE_EARTH_TO;
        for (int i = 0; i < outer; i++) {
            points[i + 1] = planetPass(i + 2);
            looks[i + 1] = planetAt(i + 2);
            times[i + 1] = PLANET_PASS_AT[i];
        }
        points[outer + 1] = solarOverview();
        looks[outer + 1] = SPACE_SUN;
        times[outer + 1] = SOLAR_OVERVIEW_AT;
        int k = 0;
        while (k + 2 < times.length && time >= times[k + 1]) k++;
        float u = Mth.clamp((time - times[k]) / (times[k + 1] - times[k]), 0, 1);
        // the climb off Earth ends at rest: the flight out starts from rest too
        if (k == 0) u = u * u * (2 - u);
        Vec3 before = points[Math.max(k - 1, 0)];
        Vec3 after = points[Math.min(k + 2, points.length - 1)];
        Vec3 eye = catmullRom(before, points[k], points[k + 1], after, u);
        // The eyes are on the planet ahead, and move on to the one after it as the camera sweeps past:
        // the planet being passed goes by at the side of the frame rather than dragging the view round.
        // The first turn, from Earth and the Moon to Mars, comes out of the climb.
        int last = looks.length - 1;
        Vec3 ahead = k == 0 ? looks[0].lerp(looks[1], smooth(u, 0, 0.95f)) : looks[k + 1];
        // Past the last planet the eyes go on ahead into the dark beyond it; the turn back toward the
        // Sun waits for the last stretch, which is long enough for it.
        Vec3 beyond = looks[last - 1].add(looks[last - 1].subtract(looks[last - 2]));
        Vec3 then = k + 2 < last ? looks[k + 2] : beyond;
        Vec3 target = k + 1 == last ? beyond.lerp(looks[last], smooth(u, 0, 1))
                : ahead.lerp(then, smooth(u, k == 0 ? 0.55f : 0.25f, 1));
        return new Space(eye, target, 60, Vec3.ZERO, 0, 0, 0, 0, universe, web, 0, 0, UP);
    }

    static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        return p1.scale(2).add(p2.subtract(p0).scale(t)).add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(t2))
                .add(p3.subtract(p0).add(p1.scale(3)).subtract(p2.scale(3)).scale(t3)).scale(0.5);
    }

    /** How far the front of the lines has spread, in web cells from our galaxy (the shader's WEB_REACH). */
    public static float webReach(float time) {
        if (time < WEB_AT) return 0;
        return (float) (Math.pow(smooth(time, WEB_AT, ZOOM_IN_AT - 6), 2.2) * WEB_REACH);
    }

    /** The slow turn of the view out in the universe, held from the zoom in on, so the dive starts where it was. */
    private static Vec3 universeTurn(Vec3 direction, float time) {
        double turn = (Math.min(time, ZOOM_IN_AT) - UNIVERSE_AT) * 0.004;
        return new Vec3(direction.x * Math.cos(turn) - direction.z * Math.sin(turn), direction.y,
                direction.x * Math.sin(turn) + direction.z * Math.cos(turn)).normalize();
    }

    // ---------------------------------------------------------------- the camera in the world

    /** Where the world camera is and what it looks at, before it becomes a {@link Shot}. */
    record Pose(Vec3 position, Vec3 target, float roll, float fov) {
        /** On from this pose to another by w (0..1): it travels there and its view turns there. */
        Pose toward(Pose other, float w) {
            if (w <= 0) return this;
            if (w >= 1) return other;
            Vec3 from = target.subtract(position).normalize();
            Vec3 to = other.target.subtract(other.position).normalize();
            Vec3 position = this.position.lerp(other.position, w);
            Vec3 direction = slerp(from, to, w);
            return new Pose(position, position.add(direction.normalize().scale(10)), Mth.lerp(w, roll, other.roll),
                    Mth.lerp(w, fov, other.fov));
        }
    }

    /** Turns one unit direction into another at an even rate of turn (round the side when they are opposite). */
    static Vec3 slerp(Vec3 from, Vec3 to, float w) {
        double cos = Mth.clamp(from.dot(to), -1, 1);
        if (cos > 0.9995) return from.lerp(to, w).normalize();
        if (cos < -0.999) return swing(from, to, w);
        double angle = Math.acos(cos);
        double sin = Math.sin(angle);
        return from.scale(Math.sin((1 - w) * angle) / sin).add(to.scale(Math.sin(w * angle) / sin)).normalize();
    }

    /**
     * The drone above Garou at a height in blocks, off to his side, looking down at him at
     * DRONE_PITCH: from above and the side at once. The view the world camera shares with the space
     * camera at a hand-over.
     */
    static Pose aboveGarou(Stage stage, double height) {
        Vec3 a = stage.anchor();
        // aiming at the middle of him (he lies with his head at the anchor, his body behind it)
        Vec3 middle = a.subtract(stage.forward().scale(0.9));
        return new Pose(middle.add(0, height, 0).subtract(droneLook(stage).scale(height * DRONE_BACK)), middle, 0, HAND_OVER_FOV);
    }

    /** The drone's horizontal direction of view: from where it stands, DRONE_AZIMUTH round from behind him, toward him. */
    static Vec3 droneLook(Stage stage) {
        Vec3 behind = stage.forward().scale(-1);
        Vec3 standsAt = behind.scale(Math.cos(DRONE_AZIMUTH)).add(stage.side().scale(Math.sin(DRONE_AZIMUTH)));
        return standsAt.scale(-1).normalize();
    }

    /**
     * The opening, in one camera that never turns: the drone, high above the land and well off to
     * Garou's side, looking down at him at DRONE_PITCH as he lies beaten, the land stretching away
     * beyond him, drawing slowly back while night falls and the typhoon comes down around him; then,
     * from LOOK_UP_AT, pulling back and up along the same line of sight, faster and faster, until the
     * hand-over to space at HAND_OVER_HEIGHT.
     */
    static Pose openingPose(Stage stage, float t) {
        final double start = DRONE_DISTANCE * Math.sin(DRONE_PITCH);
        final double held = start * 1.2;
        double height;
        if (t < LOOK_UP_AT) {
            height = start + (held - start) * smooth(t, 0, LOOK_UP_AT);
        } else {
            double u = (t - LOOK_UP_AT) / (double) (MOON_AT - LOOK_UP_AT);
            height = held + (HAND_OVER_HEIGHT - held) * Math.pow(u, 2.2);
        }
        return aboveGarou(stage, height);
    }

    /**
     * Down from the hand-over along the drone's line of sight, slowing onto the drone's height over
     * him; the beam of light bursts up out of him; and straight back up the same line, faster and
     * faster, to the next hand-over. The camera never turns.
     */
    static Pose returnPose(Stage stage, float t) {
        double held = DRONE_DISTANCE * Math.sin(DRONE_PITCH) * 1.2;
        double height;
        if (t < RISE_OUT_AT) {
            // as fast as the space camera was coming down, settling on the held height
            double fall = HAND_OVER_HEIGHT * Math.exp(-(t - ARRIVE_AT) * DESCENT);
            height = held + softAbove(fall, held);
        } else {
            double u = (t - RISE_OUT_AT) / (double) (ZOOM_OUT_AT - RISE_OUT_AT);
            height = held + (HAND_OVER_HEIGHT - held) * Math.pow(u, 2.4);
        }
        return aboveGarou(stage, height);
    }

    /** How far a falling height still is above where it settles, eased so it lands without a bump. */
    static double softAbove(double fall, double held) {
        double over = fall - held;
        double knee = held * 0.5;
        return over > knee ? over : knee * Math.exp(over / knee - 1);
    }

    /** Coming down out of the clouds behind Garou's fall, closing on the spot where he lands. */
    static Pose fallPose(Stage stage, float t) {
        Vec3 head = meteorHead(stage, t);
        Vec3 a = stage.anchor();
        float p = smooth(t, FALL_INTO_CLOUDS_AT - VEIL_HALF, IMPACT_AT);
        // behind the streak and beside it, but never closer to the ground than the crater's rim
        Vec3 position = head.add(stage.moonDirection().scale(Mth.lerp(p, 30, 16))).add(stage.side().scale(Mth.lerp(p, 4, 10)));
        position = new Vec3(position.x, Math.max(position.y, a.y + 9), position.z);
        Pose follow = new Pose(position, head.lerp(a, 0.4 + 0.4 * p), -4, 72);
        // from the hand-over, high straight above the spot looking down, descending onto the follow
        double height = HAND_OVER_HEIGHT * Math.exp(-(t - FALL_INTO_CLOUDS_AT) / 14.0);
        return aboveGarou(stage, Math.max(height, 40)).toward(follow, smooth(t, FALL_INTO_CLOUDS_AT + 2, FALL_INTO_CLOUDS_AT + 18));
    }

    /** Low in front of him as he stands up in the crater, pushing in. */
    static Pose risePose(Stage stage, float t) {
        float p = smooth(t, IMPACT_AT, GIFTS_AT);
        Vec3 a = stage.anchor();
        Vec3 position = a.add(stage.forward().scale(4.2 - 1.0 * p)).add(stage.side().scale(0.9)).add(0, 0.5, 0);
        return new Pose(position, a.add(0, 0.6 + 0.6 * p, 0), 4, 64);
    }

    /** Over his shoulder onto his open hand, the two lights coming down out of the sky into it. */
    static Pose giftsPose(Stage stage, float t) {
        Vec3 a = stage.anchor();
        // (before they appear, where they will come from, so the camera is already turning to them)
        Gifts gifts = gifts(stage, Math.max(t, GIFTS_AT));
        Vec3 position = a.add(stage.side().scale(1.0)).subtract(stage.forward().scale(0.8)).add(0, 1.55, 0);
        Vec3 between = gifts == null ? stage.hand() : gifts.sun().lerp(gifts.moon(), 0.5);
        return new Pose(position, between.lerp(stage.hand(), 0.55), 0, 50);
    }

    /** Close on the fist as it closes. */
    static Pose crushPose(Stage stage) {
        Vec3 hand = stage.hand();
        return new Pose(hand.add(stage.side().scale(0.75)).subtract(stage.forward().scale(0.25)).add(0, 0.25, 0), hand, -6, 42);
    }

    /** In front of him, his fighting stance in the crater. */
    static Pose releasePose(Stage stage) {
        Vec3 a = stage.anchor();
        return new Pose(a.add(stage.forward().scale(3.6)).add(stage.side().scale(1.2)).add(0, 0.9, 0), a.add(0, 1.05, 0), 3, 62);
    }

    /**
     * The world camera at time t: one move through the whole ascension, each stretch handing on to the
     * next by travelling and turning into it rather than cutting. While the camera is out in space the
     * world is not seen; it waits where the next stretch in the world picks up.
     */
    static Pose worldPose(Stage stage, float t) {
        if (t < MOON_AT + VEIL_HALF) return openingPose(stage, t);
        if (t < ARRIVE_AT - VEIL_HALF) return returnPose(stage, ARRIVE_AT - VEIL_HALF);
        if (t < ZOOM_OUT_AT + VEIL_HALF) return returnPose(stage, t);
        if (t < FALL_INTO_CLOUDS_AT - VEIL_HALF) return fallPose(stage, FALL_INTO_CLOUDS_AT - VEIL_HALF);
        if (t < IMPACT_AT) return fallPose(stage, t);
        if (t < GIFTS_AT - 12)
            return fallPose(stage, IMPACT_AT).toward(risePose(stage, t), smooth(t, IMPACT_AT + 1, IMPACT_AT + 18));
        if (t < CRUSH_AT - 10)
            return risePose(stage, t).toward(giftsPose(stage, t), smooth(t, GIFTS_AT - 12, GIFTS_AT + 26));
        return giftsPose(stage, t).toward(crushPose(stage), smooth(t, CRUSH_AT - 10, CRUSH_AT + 14));
    }

    private static Shot shot(Stage stage, float time, float sinceRelease) {
        if (sinceRelease >= 0) {
            // the release: on from wherever the camera was to his fighting stance, then back to the player
            float weight = 1 - smooth(sinceRelease, CAMERA_HOLD, CAMERA_HOLD + CAMERA_RETURN);
            Pose was = worldPose(stage, Math.min(time - sinceRelease, BUILDUP));
            return look(was.toward(releasePose(stage), smooth(sinceRelease, 0, 24)), weight);
        }
        return look(worldPose(stage, Math.min(time, BUILDUP)), 1);
    }

    /** Garou coming down from the Moon: where the head of the streak is. Mirrors meteorStreak() in the shader. */
    static Vec3 meteorHead(Stage stage, float time) {
        float fall = smooth(time, FALL_INTO_CLOUDS_AT - VEIL_HALF, IMPACT_AT);
        Vec3 sky = stage.head().add(stage.moonDirection().scale(420));
        return sky.lerp(stage.head(), fall * fall);
    }

    private static Shot look(Pose pose, float weight) {
        Vec3 d = pose.target().subtract(pose.position()).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-d.y, -1, 1)));
        return new Shot(pose.position(), yaw, pitch, pose.roll(), pose.fov(), weight);
    }

    static float smooth(float x, float from, float to) {
        float t = Mth.clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Rises over [inFrom, inTo], holds, falls over [outFrom, outTo]. */
    static float window(float x, float inFrom, float inTo, float outFrom, float outTo) {
        return smooth(x, inFrom, inTo) * (1 - smooth(x, outFrom, outTo));
    }
}
