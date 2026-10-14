package com.onepunchcrafts.client.render;

import com.onepunchcrafts.content.GarouContent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The authored timing and framing of Garou's cosmic ascension, as pure functions of time.
 *
 * <p>The buildup runs for exactly {@link GarouContent#ASCENSION_TICKS}, the same constant the
 * server effect uses, so the cinematic cannot drift from the moment the form arrives; the
 * impact of his fall is {@link GarouContent#ASCENSION_IMPACT_TICK}, when the server opens the
 * crater. The release is not scheduled here: it starts when the server hands the form over
 * (the natural end or a skip), and everything after it is measured from that tick.
 *
 * <p>Beats: Garou lies beaten on the ground → a typhoon comes down on him and, through its eye,
 * he sees the Moon → God climbs onto it from behind, as chapter 153 draws it: a hand over the
 * limb, the arm and head, the body hauled up, standing → it comes down to Earth and walks to him
 * → the view pulls out past Earth, the Sun and the galaxy → out further, into a universe of galaxies → lines of light join one galaxy
 * to the next, faster and faster, until all are joined → the view falls back in to the Moon
 * ("the Moon watches") → Garou comes down from it like a meteor and opens a crater → he stands
 * in it → the Sun and the Moon, tiny, come down into his open hand → he crushes them → the
 * release: his fighting stance, transformed.
 *
 * <p>Space shots live in their own frame: Earth radii, Earth at the origin.
 */
public final class GarouAscensionScript {
    public static final int BUILDUP = GarouContent.ASCENSION_TICKS;
    public static final int RELEASE_TAIL = 70;
    /** If the server never answers (lost packet, dimension change) the cinematic lets go here. */
    public static final int RELEASE_TIMEOUT = BUILDUP + 60;

    public static final int TYPHOON_AT = 50;
    public static final int LOOK_UP_AT = 95;
    public static final int MOON_AT = 130;
    /**
     * God climbing onto the Moon from behind it, in four cuts as the page draws them: a hand coming
     * over the limb, the arm and the head, the body hauled up onto it, standing on top.
     */
    public static final int EMERGE_FROM = 134;
    public static final int EMERGE_TO = 294;
    public static final int MOON_CUTS = 4;
    public static final int RISE_TO = EMERGE_TO;
    public static final int POINT_AT = EMERGE_TO - 6;
    public static final int ARRIVE_AT = 320;

    /*
     * With the chapter's panels (a resource pack's god_moon_panels): the 3D Moon is flown into the
     * framing of the first panel and dissolved into it, then the panels follow by cuts.
     */
    /** The 3D Moon's colours start turning into the panel's. */
    public static final int PANEL_GRADE_AT = MOON_AT + 12;
    /** The camera is on the first panel's framing; the dissolve runs to MATCH_END. */
    public static final int MATCH_AT = 168;
    public static final int MATCH_END = 178;
    /** When each panel takes over: the first during the dissolve, the others by cuts. */
    public static final int[] PANEL_AT = {MATCH_AT, 208, 236, 264};
    /** Vertical field of view of the 3D camera on the Moon while it is matched to a panel. */
    static final float MATCH_FOV = 30;
    /** How much further out the approach starts than the matched framing. */
    static final double APPROACH_FROM = 8;
    /**
     * How fast the view keeps closing in at the match, per tick in log scale: the 3D camera and the
     * panel's zoom run at this same rate through the dissolve, so nothing stops when they swap.
     */
    static final double MATCH_DRIFT = 0.004;
    public static final int ZOOM_OUT_AT = 392;
    public static final int UNIVERSE_AT = 468;
    public static final int WEB_AT = 608;
    public static final int ZOOM_IN_AT = 718;
    public static final int MOON_TEXT_AT = 770;
    public static final int FALL_AT = 808;
    public static final int IMPACT_AT = GarouContent.ASCENSION_IMPACT_TICK;
    public static final int GIFTS_AT = 876;
    public static final int CRUSH_AT = 938;

    static final int CAMERA_HOLD = 34;
    static final int CAMERA_RETURN = 22;
    static final double MOON_ELEVATION = Math.toRadians(52.0);

    /** The presence walking over the land, in blocks, head to feet. */
    public static final float WALK_HEIGHT = 46.0f;
    /** Where it arrives and where it stops, in blocks in front of Garou. */
    static final double WALK_FROM = 95.0;
    static final double WALK_TO = 24.0;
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
    public static final float WEB_REACH = 26;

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
     * spread (0..1, all joined at 1).
     */
    public record Space(Vec3 eye, Vec3 target, float fov, Vec3 god, float godScale, float figure, float point,
                        float galaxy, float universe, float web, float emerge, float moonSky) {}

    /** The presence walking on the land: its feet, height, how far into its stride, and whether it is there at all. */
    public record Walk(Vec3 feet, float height, float stride, float visible) {}

    /** The Sun and the Moon coming down into Garou's hand, and how far his fist has closed on them. */
    public record Gifts(Vec3 sun, Vec3 moon, float radius, float visible, float crush) {}

    /**
     * A drawn panel on screen: which one, how far the dissolve into it has gone ({@code mix}), how
     * far the 3D Moon's colours have turned into it ({@code grade}), and the 2D camera on it: the
     * centre of the view in fractions of the panel (x of its width, y of its height from the top)
     * and the view's height in panel heights; and how much of the letterbox stays ({@code bars}),
     * which slides away once the panels have the screen, so they show whole.
     */
    public record PanelShot(int index, float mix, float grade, float centreX, float centreY, float height, float bars) {}

    /** Everything one frame of the ascension needs; every scalar is 0..1 unless noted. */
    public record Frame(Beat beat, Shot shot, Space space, PanelShot panel, Walk walk, Gifts gifts,
                        float skyDark, float typhoon, float arrivalFlash, float meteor, float ink, float speedLines,
                        float flash, float invert, float moonText, float title) {}

    private GarouAscensionScript() {}

    /**
     * @param time       ticks since the ascension started (with partial tick)
     * @param releasedAt tick the form was handed over, or {@code NaN} while it is still coming
     */
    public static Frame frame(Stage stage, float time, float releasedAt) {
        return frame(stage, time, releasedAt, java.util.List.of(), 16 / 9f);
    }

    /**
     * @param panels the chapter's Moon panels from a resource pack, or empty for the 3D-only cut
     * @param aspect the screen's width over its height, which the match to a panel depends on
     */
    public static Frame frame(Stage stage, float time, float releasedAt, java.util.List<GarouMoonPanels.Panel> panels,
                              float aspect) {
        boolean usePanels = !panels.isEmpty() && panels.get(0).hasMoon();
        boolean released = !Float.isNaN(releasedAt) && time >= releasedAt;
        float sinceRelease = released ? time - releasedAt : -1;
        Beat beat = released ? Beat.RELEASE : beat(time);

        // night falls over the land, and lifts again once he stands in the crater
        float skyDark = smooth(time, 10, 60) * (1 - smooth(time, IMPACT_AT + 20, CRUSH_AT));
        // the funnel comes down until it stands on Garou, then lifts away when the presence arrives
        float typhoon = smooth(time, TYPHOON_AT, LOOK_UP_AT) * (1 - smooth(time, ARRIVE_AT - 10, ARRIVE_AT + 20));
        float arrivalFlash = window(time, ARRIVE_AT, ARRIVE_AT + 2, ARRIVE_AT + 6, ARRIVE_AT + 20);
        float meteor = time < IMPACT_AT ? smooth(time, FALL_AT, IMPACT_AT) : 0;
        // inked outlines over full colour on the land; space is left clean
        float ink = smooth(time, 0, 16) * (1 - window(time, ZOOM_OUT_AT - 4, ZOOM_OUT_AT + 10, FALL_AT - 6, FALL_AT));
        float speedLines = window(time, FALL_AT, FALL_AT + 6, IMPACT_AT, IMPACT_AT + 8)
                + window(time, CRUSH_AT, CRUSH_AT + 4, BUILDUP, BUILDUP + 10);
        float moonText = window(time, MOON_TEXT_AT, MOON_TEXT_AT + 8, FALL_AT - 6, FALL_AT);
        // the impact of his fall: a white hit
        float flash = time >= IMPACT_AT ? (float) Math.exp(-(time - IMPACT_AT) * 1.4) : 0;
        float invert = 0;
        float title = 0;
        Gifts gifts = gifts(stage, time);

        if (released) {
            float fade = 1 - smooth(sinceRelease, 20, RELEASE_TAIL - 6);
            skyDark *= fade;
            typhoon = 0;
            meteor = 0;
            gifts = null;
            ink *= 1 - smooth(sinceRelease, 6, 28);
            speedLines = 0;
            moonText = 0;
            flash = Math.max(flash, (float) Math.exp(-sinceRelease * 1.2));
            invert = sinceRelease >= 2 && sinceRelease < 5 ? 1 : 0;
            title = window(sinceRelease, 24, 30, RELEASE_TAIL - 12, RELEASE_TAIL - 2);
        }

        boolean onPanels = usePanels && !released && time >= MOON_AT && time < ARRIVE_AT;
        Space space = released ? null : onPanels ? panelApproach(panels.get(0), time, aspect) : space(time);
        PanelShot panel = onPanels ? panelShot(panels, time, aspect) : null;
        return new Frame(beat, shot(stage, time, sinceRelease), space, panel,
                released ? null : walk(stage, time), gifts, skyDark, typhoon, arrivalFlash, meteor, ink,
                Math.min(1, speedLines), flash, invert, moonText, title);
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

    /** The presence on the land: it appears far off in a column of light and walks up to Garou. */
    static Walk walk(Stage stage, float time) {
        if (time < ARRIVE_AT || time >= ZOOM_OUT_AT) return null;
        float progress = smooth(time, ARRIVE_AT + 8, ZOOM_OUT_AT - 6);
        double distance = Mth.lerp(progress, WALK_FROM, WALK_TO);
        Vec3 feet = stage.anchor().add(stage.forward().scale(distance));
        // a slow, heavy stride: about two steps every three seconds
        float stride = (time - ARRIVE_AT) / 30f;
        float visible = smooth(time, ARRIVE_AT + 2, ARRIVE_AT + 10);
        return new Walk(feet, WALK_HEIGHT, stride, visible);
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
    private record PanelView(float x, float y, float height) {}

    /**
     * The whole panel on screen: filling it when the panel is about as wide as the screen (a sliver
     * off the long side), or its full height centred when it is much taller, with its own sky
     * filling the sides.
     */
    private static PanelView baseView(GarouMoonPanels.Panel panel, float aspect) {
        boolean cover = panel.aspect() >= aspect * 0.75f;
        return new PanelView(0.5f, 0.5f, cover ? Math.min(1, panel.aspect() / aspect) : 1);
    }

    /**
     * The base view zoomed in by {@code zoom} toward the point (x, y) of the panel, kept inside the
     * panel where it covers the screen.
     */
    private static PanelView zoomed(GarouMoonPanels.Panel panel, float aspect, float zoom, float x, float y) {
        return zoomed(panel, aspect, zoom, x, y, 1);
    }

    /**
     * As above, with {@code keepInside} (0..1) how far the view is pulled back inside the panel. The
     * first panel zooms toward the Moon's centre, which lies below it; through the dissolve that view
     * must track the 3D camera exactly, so it is only pulled inside once the 3D view is gone.
     */
    private static PanelView zoomed(GarouMoonPanels.Panel panel, float aspect, float zoom, float x, float y,
                                    float keepInside) {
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

    /** Which panel is up, the dissolve, the colour turn and the 2D camera, during the panel cut. */
    static PanelShot panelShot(java.util.List<GarouMoonPanels.Panel> panels, float time, float aspect) {
        int index = 0;
        while (index + 1 < panels.size() && index + 1 < PANEL_AT.length && time >= PANEL_AT[index + 1]) index++;
        GarouMoonPanels.Panel panel = panels.get(index);
        PanelView view;
        if (index == 0) {
            // closing in on the Moon's centre at the same rate as the 3D camera was
            float zoom = (float) Math.exp(MATCH_DRIFT * Math.max(time - MATCH_AT, 0));
            view = zoomed(panel, aspect, zoom, panel.moonX(), panel.moonY(), smooth(time, MATCH_END, MATCH_END + 20));
        } else {
            float end = index + 1 < PANEL_AT.length && index + 1 < panels.size() ? PANEL_AT[index + 1] : ARRIVE_AT;
            float progress = Mth.clamp((time - PANEL_AT[index]) / (end - PANEL_AT[index]), 0, 1);
            float zoom = 1 + (panel.zoom() - 1) * (progress * (2 - progress));
            view = zoomed(panel, aspect, zoom, panel.focusX(), panel.focusY());
        }
        return new PanelShot(index, smooth(time, MATCH_AT, MATCH_END), smooth(time, PANEL_GRADE_AT, MATCH_AT),
                view.x(), view.y(), view.height(), 1 - smooth(time, MATCH_END, MATCH_END + 15));
    }

    /** The direction, in the camera's frame (x right, y up, z ahead), through a point of the screen (0..1, y up). */
    static Vec3 screenRay(double sx, double sy, float aspect) {
        double tan = Math.tan(Math.toRadians(MATCH_FOV) / 2);
        return new Vec3((2 * sx - 1) * tan * aspect, (2 * sy - 1) * tan, 1).normalize();
    }

    /**
     * Where the first panel's drawn Moon sits on screen at the match: its centre and the top of its
     * outline, as screen fractions (y up).
     */
    static double[] panelMoonOnScreen(GarouMoonPanels.Panel panel, float aspect) {
        PanelView view = zoomed(panel, aspect, 1, panel.moonX(), panel.moonY());
        float a = panel.aspect();
        double radius = panel.moonRadius() * a;   // in panel heights
        double cx = 0.5 + (panel.moonX() - view.x()) * a / (aspect * view.height());
        double cy = 0.5 - (panel.moonY() - view.y()) / view.height();
        double topY = 0.5 - (panel.moonY() - radius - view.y()) / view.height();
        return new double[]{cx, cy, topY};
    }

    /**
     * The 3D camera flying in on the Moon until it shows it exactly as the first panel draws it. It
     * looks level toward the Moon from Earth's side. A sphere seen at distance d fills a cone of
     * half-angle asin(R / d) around the ray to its centre, so the camera turns until the Moon's centre
     * lies on the ray through the panel's Moon centre, and stands at the distance whose cone reaches
     * the ray through the top of the panel's Moon. The approach comes in from further out along that
     * ray, slowing to MATCH_DRIFT at the match and holding it through the dissolve; it starts with the
     * Moon in the middle of the frame and turns onto the panel's framing on the way.
     */
    static Space panelApproach(GarouMoonPanels.Panel first, float time, float aspect) {
        double[] onScreen = panelMoonOnScreen(first, aspect);
        Vec3 centreRay = screenRay(onScreen[0], onScreen[1], aspect);
        Vec3 topRay = screenRay(onScreen[0], onScreen[2], aspect);
        double angle = Math.acos(Mth.clamp(centreRay.dot(topRay), -1, 1));
        double matched = SPACE_MOON_RADIUS / Math.sin(angle);

        // log of the distance over the matched one: easing in from APPROACH_FROM times further,
        // reaching the steady drift at the match, holding it until the panel has taken over
        float t = Math.min(time, MATCH_END);
        double span = MATCH_AT - MOON_AT;
        double logDistance;
        if (t < MATCH_AT) {
            double q = (t - MOON_AT) / span;
            double ease = Math.log(APPROACH_FROM) - MATCH_DRIFT * span;
            logDistance = ease * (1 - q) * (1 - q) + MATCH_DRIFT * (MATCH_AT - t);
        } else {
            logDistance = -MATCH_DRIFT * (t - MATCH_AT);
        }
        double distance = matched * Math.exp(logDistance);

        // from the Moon centred to the panel's framing
        float turn = smooth(t, MOON_AT, MOON_AT + (float) span * 0.75f);
        Vec3 ray = new Vec3(0, 0, 1).lerp(centreRay, turn).normalize();
        Vec3 ahead = new Vec3(SPACE_MOON.x, 0, SPACE_MOON.z).normalize();
        Vec3 right = ahead.cross(UP).normalize();
        Vec3 toMoon = right.scale(ray.x).add(UP.scale(ray.y)).add(ahead.scale(ray.z));
        Vec3 eye = SPACE_MOON.subtract(toMoon.scale(distance));
        return new Space(eye, eye.add(ahead), MATCH_FOV, Vec3.ZERO, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    /** The space shots, or null outside them. */
    static Space space(float time) {
        if (time >= MOON_AT && time < ARRIVE_AT) return moonShot(time);
        if (time >= ZOOM_OUT_AT && time < FALL_AT) return cosmos(time);
        return null;
    }

    /**
     * God climbing onto the Moon from behind it, cut by cut as chapter 153 draws it, low over the
     * curve of the limb against a deep blue sky (moonSky): a hand comes over the edge and grips it;
     * the arm and the head follow, one hand planted; the body is hauled up onto the surface; then,
     * from further and lower, he stands on top of it. Emerge runs 0..1 across the four, as the
     * shader's picture strip does, and each cut pushes in a little.
     */
    static Space moonShot(float time) {
        float emerge = Mth.clamp((time - EMERGE_FROM) / (float) (EMERGE_TO - EMERGE_FROM), 0, 1);
        int cut = Math.min((int) (emerge * MOON_CUTS), MOON_CUTS - 1);
        float push = emerge * MOON_CUTS - cut;
        Vec3 top = SPACE_MOON.add(UP.scale(SPACE_MOON_RADIUS));
        // level across toward Earth, so each cut's height over the limb is its own
        Vec3 toEarth = new Vec3(-SPACE_MOON.x, 0, -SPACE_MOON.z).normalize();
        Vec3 side = toEarth.cross(UP).normalize();
        Vec3 eye;
        Vec3 aim;
        float fov;
        switch (cut) {
            case 0 -> {
                // the hand: close, nearly level with the limb
                eye = top.add(toEarth.scale(1.25 - 0.12 * push)).add(UP.scale(0.05)).add(side.scale(0.08));
                aim = top.add(UP.scale(0.1));
                fov = 30;
            }
            case 1 -> {
                // the arm and the head over the edge
                eye = top.add(toEarth.scale(1.4 - 0.1 * push)).add(UP.scale(0.06)).subtract(side.scale(0.06));
                aim = top.add(UP.scale(0.2));
                fov = 34;
            }
            case 2 -> {
                // the body hauled up onto it, hands planted
                eye = top.add(toEarth.scale(1.55 - 0.1 * push)).add(UP.scale(0.04));
                aim = top.add(UP.scale(0.24));
                fov = 36;
            }
            default -> {
                // standing on top, seen from below
                eye = top.add(toEarth.scale(2.3 - 0.15 * push)).add(UP.scale(-0.35));
                aim = top.add(UP.scale(0.5));
                fov = 38;
            }
        }
        // without pictures, the presence of light rises out of the Moon instead
        float rise = smooth(time, MOON_AT + 4, RISE_TO);
        Vec3 feet = top.subtract(UP.scale(SPACE_FIGURE_HEIGHT * (1 - rise)));
        Vec3 head = feet.add(UP.scale(SPACE_FIGURE_HEIGHT * 0.93));
        return new Space(eye, aim, fov, head, SPACE_FIGURE_HEIGHT, 1, smooth(time, POINT_AT, POINT_AT + 14), 0, 0, 0,
                emerge, 1);
    }

    /**
     * The pull-out and the fall back in. The camera's distance from what it looks at changes
     * exponentially, so every order of scale gets the same screen time: Garou's sky, Earth, the
     * Sun's system, our galaxy, the universe of galaxies — and back down to the Moon.
     */
    static Space cosmos(float time) {
        Vec3 garou = SPACE_GAROU;
        Vec3 sun = SPACE_SUN;
        Vec3 galaxy = SPACE_GALAXY;
        Vec3 aboveGalaxy = new Vec3(0.25, 1.0, 0.15).normalize();
        // the other galaxies come in as ours shrinks, and go once the dive is back inside it
        float universe = smooth(time, UNIVERSE_AT - 20, UNIVERSE_AT + 10) * (1 - smooth(time, ZOOM_IN_AT + 30, ZOOM_IN_AT + 50));
        // the joining starts slow and runs faster and faster until every galaxy is linked
        float web = smooth(time, WEB_AT, ZOOM_IN_AT - 6);
        if (time < UNIVERSE_AT) {
            // out: up from Garou's sky until our galaxy fills the frame
            float p = smooth(time, ZOOM_OUT_AT, UNIVERSE_AT);
            double distance = 0.03 * Math.pow(2.6e5 / 0.03, p);
            Vec3 target = garou.lerp(sun, smooth(p, 0.35f, 0.62f)).lerp(galaxy, smooth(p, 0.62f, 0.95f));
            Vec3 direction = garou.lerp(aboveGalaxy, smooth(p, 0.2f, 0.9f)).normalize();
            return new Space(target.add(direction.scale(distance)), target, 55, Vec3.ZERO, 0, 0, 0,
                    smooth(p, 0.75f, 0.95f), universe, web, 0, 0);
        }
        if (time < ZOOM_IN_AT) {
            // further out: the galaxies around ours, their groups, the clusters, the superclusters,
            // then a slow drift and turn while the lines spread
            double distance = 2.6e5 * Math.pow(SPACE_UNIVERSE_DISTANCE / 2.6e5, linear(time, UNIVERSE_AT, WEB_AT));
            if (time > WEB_AT) distance = SPACE_UNIVERSE_DISTANCE
                    * Math.pow(SPACE_WEB_DISTANCE / SPACE_UNIVERSE_DISTANCE, smooth(time, WEB_AT, ZOOM_IN_AT));
            return new Space(galaxy.add(universeTurn(aboveGalaxy, time).scale(distance)), galaxy, 58, Vec3.ZERO, 0, 0, 0, 1,
                    universe, web, 0, 0);
        }
        // back in: from the universe to our galaxy, the Sun, and close on the Moon's face
        float p = smooth(time, ZOOM_IN_AT, FALL_AT - 4);
        double distance = SPACE_WEB_DISTANCE * Math.pow(1.6 / SPACE_WEB_DISTANCE, p);
        Vec3 target = galaxy.lerp(sun, smooth(p, 0.3f, 0.6f)).lerp(SPACE_MOON, smooth(p, 0.6f, 0.88f));
        Vec3 fromEarth = SPACE_MOON.normalize().scale(-1);
        Vec3 direction = universeTurn(aboveGalaxy, time).lerp(fromEarth.add(UP.scale(0.15)).normalize(), smooth(p, 0.45f, 0.9f)).normalize();
        return new Space(target.add(direction.scale(distance)), target, 50, Vec3.ZERO, 0, 0, 0,
                1 - smooth(p, 0.3f, 0.5f), universe, 1, 0, 0);
    }

    /**
     * Out among the galaxies the zoom runs at a steady pace per order of scale, eased only at
     * either end, so groups, clusters and superclusters each get their moment.
     */
    static float linear(float x, float from, float to) {
        final float ease = 0.15f;
        float t = Mth.clamp((x - from) / (to - from), 0, 1);
        float travelled = t < ease ? t * t / (2 * ease)
                : t > 1 - ease ? 1 - ease - (1 - t) * (1 - t) / (2 * ease)
                : t - ease / 2;
        return travelled / (1 - ease);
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

    private static Shot shot(Stage stage, float time, float sinceRelease) {
        Vec3 a = stage.anchor();
        Vec3 f = stage.forward();
        Vec3 s = stage.side();
        Vec3 head = stage.head();
        float weight = sinceRelease < 0 ? 1 : 1 - smooth(sinceRelease, CAMERA_HOLD, CAMERA_HOLD + CAMERA_RETURN);
        if (sinceRelease >= 0) {
            // the release: in front of him, his fighting stance in the crater, before the camera returns
            Vec3 position = a.add(f.scale(3.6)).add(s.scale(1.2)).add(0, 0.9, 0);
            return look(position, a.add(0, 1.05, 0), 3, 62, weight);
        }
        float t = Math.min(time, BUILDUP);
        // the space shots hide the world camera; hold it somewhere cheap to draw
        if (t >= MOON_AT && t < ARRIVE_AT || t >= ZOOM_OUT_AT && t < FALL_AT) t = LOOK_UP_AT;

        if (t < TYPHOON_AT) {
            // over his face as he lies beaten, the camera slowly drawing back
            float p = t / TYPHOON_AT;
            Vec3 position = head.add(0, 1.4 + 1.2 * p, 0).add(s.scale(0.5 + 0.6 * p)).subtract(f.scale(0.3));
            return look(position, head, -10, 55, weight);
        }
        if (t < LOOK_UP_AT) {
            // beside him on the ground, the camera tilting up as the typhoon comes down on him
            float p = smooth(t, TYPHOON_AT, LOOK_UP_AT);
            Vec3 position = head.add(s.scale(3.0)).add(0, 0.8, 0).subtract(f.scale(1.0));
            return look(position, head.add(0, 2 + 60 * p, 0).add(f.scale(6 * p)), -6, 70, weight);
        }
        if (t < ARRIVE_AT) {
            // his view: up through the eye of the typhoon to the Moon
            Vec3 position = head.add(0, 0.3, 0);
            return look(position, position.add(stage.moonDirection().scale(100)), 0, 78, weight);
        }
        if (t < ZOOM_OUT_AT) {
            // low behind Garou on the ground, the presence coming toward him across the land
            Walk walk = walk(stage, t);
            Vec3 position = a.subtract(f.scale(3.0)).add(s.scale(1.4)).add(0, 0.6, 0);
            Vec3 target = walk == null ? a.add(f.scale(40)) : walk.feet().add(0, WALK_HEIGHT * 0.55, 0);
            return look(position, target, 3, 70, weight);
        }
        if (t < IMPACT_AT) {
            // wide and low, following the streak of his fall down out of the sky onto this spot
            Vec3 position = a.add(s.scale(38)).subtract(f.scale(30)).add(0, 6, 0);
            return look(position, meteorHead(stage, t).lerp(a, 0.35), -4, 70, weight);
        }
        if (t < GIFTS_AT) {
            // low in front of him as he stands up in the crater, pushing in
            float p = smooth(t, IMPACT_AT, GIFTS_AT);
            Vec3 position = a.add(f.scale(4.2 - 1.0 * p)).add(s.scale(0.9)).add(0, 0.5, 0);
            return look(position, a.add(0, 0.6 + 0.6 * p, 0), 4, 64, weight);
        }
        if (t < CRUSH_AT) {
            // over his shoulder onto his open hand, the two lights coming down out of the sky into it
            Gifts gifts = gifts(stage, t);
            Vec3 position = a.add(s.scale(1.0)).subtract(f.scale(0.8)).add(0, 1.55, 0);
            Vec3 between = gifts == null ? stage.hand() : gifts.sun().lerp(gifts.moon(), 0.5);
            return look(position, between.lerp(stage.hand(), 0.55), 0, 50, weight);
        }
        // close on the fist as it closes
        Vec3 hand = stage.hand();
        Vec3 position = hand.add(s.scale(0.75)).subtract(f.scale(0.25)).add(0, 0.25, 0);
        return look(position, hand, -6, 42, weight);
    }

    /** Garou coming down from the Moon: where the head of the streak is. Mirrors meteorStreak() in the shader. */
    static Vec3 meteorHead(Stage stage, float time) {
        float fall = smooth(time, FALL_AT, IMPACT_AT);
        Vec3 sky = stage.head().add(stage.moonDirection().scale(420));
        return sky.lerp(stage.head(), fall * fall);
    }

    private static Shot look(Vec3 position, Vec3 target, float roll, float fov, float weight) {
        Vec3 d = target.subtract(position).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-d.y, -1, 1)));
        return new Shot(position, yaw, pitch, roll, fov, weight);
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
