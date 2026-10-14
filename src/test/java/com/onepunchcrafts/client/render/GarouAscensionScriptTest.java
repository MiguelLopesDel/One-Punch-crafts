package com.onepunchcrafts.client.render;

import com.onepunchcrafts.client.render.GarouAscensionScript.Beat;
import com.onepunchcrafts.client.render.GarouAscensionScript.Frame;
import com.onepunchcrafts.client.render.GarouAscensionScript.Stage;
import com.onepunchcrafts.content.GarouContent;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GarouAscensionScriptTest {
    private static final Stage STAGE = new Stage(new Vec3(100, 64, -40), new Vec3(0, 0, 1));

    private static Frame at(float t) { return GarouAscensionScript.frame(STAGE, t, Float.NaN); }

    @Test
    void buildupMatchesTheServerEffectAndBeatsPlayInOrder() {
        assertEquals(GarouContent.ASCENSION_TICKS, GarouAscensionScript.BUILDUP);
        assertEquals(958, GarouAscensionScript.BUILDUP, "under fifty seconds");
        Beat previous = Beat.FALLEN;
        for (float t = 0; t < GarouAscensionScript.BUILDUP; t += 0.5f) {
            Beat beat = at(t).beat();
            assertTrue(beat.ordinal() >= previous.ordinal(), "beat went back at " + t);
            previous = beat;
        }
        assertEquals(Beat.CRUSH, previous);
    }

    @Test
    void theTyphoonComesDownOnHimAndLiftsWhenGodArrives() {
        assertEquals(0, at(0).typhoon(), 1e-4);
        assertEquals(1, at(GarouAscensionScript.LOOK_UP_AT + 5).typhoon(), 1e-4);
        assertEquals(0, at(GarouAscensionScript.ARRIVE_AT + 25).typhoon(), 1e-4);
    }

    @Test
    void onTheMoonGodRisesAndPointsAtGarou() {
        var before = at(GarouAscensionScript.MOON_AT + 1).space();
        var after = at(GarouAscensionScript.ARRIVE_AT - 1).space();
        assertNotNull(before);
        assertEquals(1, before.figure(), 1e-6);
        assertTrue(after.god().y > before.god().y, "he rises");
        assertEquals(0, before.point(), 1e-4);
        assertEquals(1, after.point(), 1e-4);
        assertEquals(1, after.moonSky(), 1e-4, "the deep blue sky of the page behind the Moon");
    }

    @Test
    void godClimbsOntoTheMoonInFourCutsCloseOnTheLimb() {
        int cuts = GarouAscensionScript.MOON_CUTS;
        assertEquals(4, cuts, "hand, arm and head, hauled up, standing");
        float span = GarouAscensionScript.EMERGE_TO - GarouAscensionScript.EMERGE_FROM;
        Vec3 top = GarouAscensionScript.SPACE_MOON.add(0, GarouAscensionScript.SPACE_MOON_RADIUS, 0);
        GarouAscensionScript.Space[] firstOfCut = new GarouAscensionScript.Space[cuts];
        GarouAscensionScript.Space[] lastOfCut = new GarouAscensionScript.Space[cuts];
        for (int cut = 0; cut < cuts; cut++) {
            firstOfCut[cut] = at(GarouAscensionScript.EMERGE_FROM + span * cut / cuts + 0.5f).space();
            lastOfCut[cut] = at(GarouAscensionScript.EMERGE_FROM + span * (cut + 1) / cuts - 0.5f).space();
            assertTrue(firstOfCut[cut].eye().distanceTo(top) < 3, "close on the limb in cut " + cut);
            assertEquals(1, firstOfCut[cut].moonSky(), 1e-4, "the page's blue sky behind the Moon");
        }
        // cuts, not a move: the camera jumps between them
        for (int cut = 1; cut < cuts; cut++)
            assertTrue(lastOfCut[cut - 1].eye().distanceTo(firstOfCut[cut].eye()) > 0.05, "a cut before " + cut);
        // the hand is seen nearly level with the limb; the last cut looks up at him from below it
        assertTrue(firstOfCut[0].eye().y > top.y);
        assertTrue(firstOfCut[cuts - 1].eye().y < top.y);
    }

    @Test
    void godWalksUpToGarouAcrossTheLand() {
        var far = at(GarouAscensionScript.ARRIVE_AT + 9).walk();
        var near = at(GarouAscensionScript.ZOOM_OUT_AT - 1).walk();
        assertNotNull(far);
        assertTrue(far.feet().distanceTo(STAGE.anchor()) > 85);
        assertTrue(near.feet().distanceTo(STAGE.anchor()) < 30);
        assertNull(at(GarouAscensionScript.ZOOM_OUT_AT).walk());
    }

    @Test
    void godComesOutOfTheMoonAcrossTheMoonBeat() {
        assertNull(at(GarouAscensionScript.MOON_AT - 1).space(), "no space cut before the Moon");
        var start = at(GarouAscensionScript.MOON_AT + 2).space();
        var mid = at((GarouAscensionScript.MOON_AT + GarouAscensionScript.RISE_TO) / 2).space();
        var done = at(GarouAscensionScript.RISE_TO).space();
        assertNotNull(start);
        assertEquals(0, start.emerge(), 1e-4, "nothing showing yet when the Moon first fills the frame");
        assertTrue(mid.emerge() > 0.2 && mid.emerge() < 0.9, "partway out mid-beat");
        assertEquals(1, done.emerge(), 1e-4, "fully out by the end of the rise");
        assertNull(at(GarouAscensionScript.ARRIVE_AT).space(), "the panels are gone once he falls");
    }

    @Test
    void theViewPullsOutToTheUniverseThenFallsBackToTheMoon() {
        var garou = at(GarouAscensionScript.ZOOM_OUT_AT).space();
        var galaxy = at(GarouAscensionScript.UNIVERSE_AT).space();
        var universe = at(GarouAscensionScript.WEB_AT + 10).space();
        var moon = at(GarouAscensionScript.FALL_AT - 1).space();
        assertTrue(garou.eye().distanceTo(garou.target()) < 1, "starts in Garou's sky");
        assertTrue(galaxy.eye().distanceTo(galaxy.target()) > 1.0e5, "the whole galaxy in frame");
        assertEquals(1, galaxy.galaxy(), 1e-4);
        assertTrue(universe.eye().distanceTo(universe.target()) > 1.0e9, "out where the cosmic web fills the frame");
        assertEquals(1, universe.universe(), 1e-4);
        assertTrue(moon.target().distanceTo(GarouAscensionScript.SPACE_MOON) < 1e-3, "ends on the Moon");
        assertTrue(moon.eye().distanceTo(moon.target()) < 3, "close on its face");
        assertEquals(1, at(GarouAscensionScript.MOON_TEXT_AT + 20).moonText(), 1e-4);
        assertNull(at(GarouAscensionScript.FALL_AT).space());
    }

    @Test
    void theDiveBackInStartsWhereTheUniverseShotLeftOff() {
        var before = at(GarouAscensionScript.ZOOM_IN_AT - 0.01f).space();
        var after = at(GarouAscensionScript.ZOOM_IN_AT).space();
        double distance = after.eye().distanceTo(after.target());
        assertTrue(before.eye().distanceTo(after.eye()) < distance * 1.0e-4, "no jump in the camera");
    }

    @Test
    void theZoomOutGoesThroughEveryScaleAtASteadyPace() {
        double previous = 0;
        int samples = 20;
        double[] logs = new double[samples + 1];
        for (int i = 0; i <= samples; i++) {
            float t = GarouAscensionScript.UNIVERSE_AT + (GarouAscensionScript.WEB_AT - GarouAscensionScript.UNIVERSE_AT) * i / (float) samples;
            var space = at(t).space();
            double distance = space.eye().distanceTo(space.target());
            assertTrue(distance >= previous, "the view only pulls out");
            previous = distance;
            logs[i] = Math.log10(distance);
        }
        // groups, clusters and superclusters each get screen time: the middle runs at an even rate
        double first = logs[8] - logs[6];
        double second = logs[14] - logs[12];
        assertEquals(first, second, 0.05);
    }

    @Test
    void theLinesSpreadFasterAndFasterUntilTheyPassTheFrame() {
        assertEquals(0, GarouAscensionScript.webReach(GarouAscensionScript.WEB_AT), 1e-6);
        int span = GarouAscensionScript.ZOOM_IN_AT - 6 - GarouAscensionScript.WEB_AT;
        float half = GarouAscensionScript.webReach(GarouAscensionScript.WEB_AT + span / 2f);
        float all = GarouAscensionScript.webReach(GarouAscensionScript.ZOOM_IN_AT - 6);
        assertEquals(GarouAscensionScript.WEB_REACH, all, 1e-4, "every galaxy in frame linked");
        assertTrue(half < all / 3, "slow at first, then faster: " + half);
        assertEquals(1, at(GarouAscensionScript.ZOOM_IN_AT + 10).space().web(), 1e-4);
    }

    @Test
    void theSunAndTheMoonComeDownIntoHisHandAndHeCrushesThem() {
        assertNull(at(GarouAscensionScript.GIFTS_AT - 1).gifts());
        var high = at(GarouAscensionScript.GIFTS_AT + 1).gifts();
        var held = at(GarouAscensionScript.CRUSH_AT - 6).gifts();
        var crushed = at(GarouAscensionScript.BUILDUP - 2).gifts();
        assertNotNull(high);
        assertTrue(high.sun().distanceTo(STAGE.hand()) > 10, "they start high in the sky");
        assertTrue(held.sun().distanceTo(STAGE.hand()) < 0.5, "the Sun in his palm");
        assertTrue(held.moon().distanceTo(STAGE.hand()) < 0.5, "the Moon beside it");
        assertEquals(0, held.crush(), 1e-4);
        assertEquals(1, crushed.crush(), 1e-4);
    }

    @Test
    void releaseReturnsTheCameraClearsTheInkShowsTheTitleAndEnds() {
        float released = GarouAscensionScript.BUILDUP;
        Frame flash = GarouAscensionScript.frame(STAGE, released, released);
        assertEquals(Beat.RELEASE, flash.beat());
        assertEquals(1, flash.flash(), 1e-4);
        assertEquals(1, flash.shot().weight(), 1e-4);

        Frame after = GarouAscensionScript.frame(STAGE,
                released + GarouAscensionScript.CAMERA_HOLD + GarouAscensionScript.CAMERA_RETURN, released);
        assertEquals(0, after.shot().weight(), 1e-4);
        assertEquals(0, after.ink(), 1e-4);
        assertEquals(1, after.title(), 1e-4);
        assertFalse(GarouAscensionScript.finished(released + GarouAscensionScript.RELEASE_TAIL, released));
        assertTrue(GarouAscensionScript.finished(released + GarouAscensionScript.RELEASE_TAIL + 1, released));
    }

    @Test
    void aSkipGoesStraightToTheFallAndNeverShowsSpaceOrGodAfterIt() {
        for (float skippedAt : new float[]{20, 150, 200, 300, 450, 530, 700, 860, 950}) {
            for (float t = skippedAt; t < skippedAt + GarouAscensionScript.RELEASE_TAIL; t += 1) {
                Frame frame = GarouAscensionScript.frame(STAGE, t, skippedAt);
                assertEquals(Beat.RELEASE, frame.beat());
                assertNull(frame.space(), "space after skip at " + skippedAt);
                assertNull(frame.walk(), "God walking after skip at " + skippedAt);
                assertNull(frame.gifts(), "the Sun and the Moon after skip at " + skippedAt);
            }
        }
    }

    @Test
    void aMissingReleaseStillLetsGo() {
        assertFalse(GarouAscensionScript.finished(GarouAscensionScript.BUILDUP + 10, Float.NaN));
        assertTrue(GarouAscensionScript.finished(GarouAscensionScript.RELEASE_TIMEOUT + 1, Float.NaN));
    }

    // ---------------------------------------------------------------- the chapter's panels

    /** The four panels as the pack script measured them on the real cut-outs. */
    private static final java.util.List<GarouMoonPanels.Panel> PANELS = java.util.List.of(
            new GarouMoonPanels.Panel(0.4962f, 2.0957f, 0.8097f, 0.55f, 0.5f, 1.06f, 770 / 416f, 0, 0, 1, 0.16f),
            new GarouMoonPanels.Panel(0.4964f, 2.0973f, 0.8093f, 0.6f, 0.35f, 1.06f, 770 / 412f, 0, 0.16f, 1, 0.16f),
            new GarouMoonPanels.Panel(0.4965f, 2.1534f, 0.8102f, 0.55f, 0.4f, 1.06f, 770 / 402f, 0, 0.32f, 1, 0.16f),
            new GarouMoonPanels.Panel(0.4767f, 0.7613f, 0.3333f, 0.5f, 0.3f, 1.05f, 873 / 1400f, 0, 0.48f, 1, 0.52f));
    private static final float ASPECT = 16 / 9f;

    private static Frame onPanels(float t) {
        return GarouAscensionScript.frame(STAGE, t, Float.NaN, PANELS, ASPECT);
    }

    /** The world direction through screen point (sx, sy) of a space shot, y up. */
    private static Vec3 worldRay(GarouAscensionScript.Space space, double sx, double sy) {
        Vec3 ahead = space.target().subtract(space.eye()).normalize();
        Vec3 right = ahead.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(ahead);
        double tan = Math.tan(Math.toRadians(space.fov()) / 2);
        return ahead.add(right.scale((2 * sx - 1) * tan * ASPECT)).add(up.scale((2 * sy - 1) * tan)).normalize();
    }

    /** Where a point of the panel (fractions, y down) lands on screen under the panel's 2D camera. */
    private static double[] panelToScreen(GarouAscensionScript.PanelShot shot, GarouMoonPanels.Panel panel, double x, double y) {
        double a = panel.aspect();
        return new double[]{0.5 + (x - shot.centreX()) * a / (ASPECT * shot.height()), 0.5 - (y - shot.centreY()) / shot.height()};
    }

    @Test
    void atTheMatchThe3DMoonSitsExactlyWhereTheFirstPanelDrawsIt() {
        Frame frame = onPanels(GarouAscensionScript.MATCH_AT);
        GarouAscensionScript.Space space = frame.space();
        GarouAscensionScript.PanelShot shot = frame.panel();
        GarouMoonPanels.Panel first = PANELS.get(0);
        Vec3 toMoon = GarouAscensionScript.SPACE_MOON.subtract(space.eye());
        double silhouette = Math.asin(GarouAscensionScript.SPACE_MOON_RADIUS / toMoon.length());
        // along the drawn outline, from one side of the frame to the other, every point of the drawn
        // limb is on the 3D Moon's outline: its ray grazes the sphere
        double a = first.aspect();
        double r = first.moonRadius() * a;
        for (double x = 0.05; x <= 0.951; x += 0.15) {
            double dx = (x - first.moonX()) * a;
            double limbY = first.moonY() - Math.sqrt(r * r - dx * dx);
            double[] screen = panelToScreen(shot, first, x, limbY);
            Vec3 ray = worldRay(space, screen[0], screen[1]);
            double angle = Math.acos(Math.min(1, ray.dot(toMoon.normalize())));
            // within a fifth of a degree: a pixel or two at 1080p
            assertEquals(silhouette, angle, Math.toRadians(0.2), "the limb at x = " + x);
        }
    }

    @Test
    void theDissolveAndTheCutsComeOnTime() {
        assertNull(onPanels(GarouAscensionScript.MOON_AT - 1).panel(), "still in Garou's sky");
        assertEquals(0, onPanels(GarouAscensionScript.MOON_AT + 1).panel().mix(), 1e-6, "the 3D Moon first");
        assertEquals(1, onPanels(GarouAscensionScript.MATCH_AT).panel().grade(), 1e-4, "colours turned by the match");
        assertEquals(0, onPanels(GarouAscensionScript.MATCH_AT).panel().mix(), 1e-6);
        assertEquals(1, onPanels(GarouAscensionScript.MATCH_END).panel().mix(), 1e-6, "the panel has taken over");
        for (int i = 0; i < 4; i++) {
            float at = GarouAscensionScript.PANEL_AT[i];
            assertEquals(i, onPanels(at + 0.5f).panel().index(), "panel " + (i + 1) + " on its cut");
        }
        assertEquals(3, onPanels(GarouAscensionScript.ARRIVE_AT - 1).panel().index());
        assertNull(onPanels(GarouAscensionScript.ARRIVE_AT).panel(), "on to Earth");
    }

    @Test
    void theCameraAndThePanelCloseInAtTheSameRateThroughTheDissolve() {
        Frame start = onPanels(GarouAscensionScript.MATCH_AT);
        Frame later = onPanels(GarouAscensionScript.MATCH_AT + 6);
        double cameraRatio = later.space().eye().distanceTo(GarouAscensionScript.SPACE_MOON)
                / start.space().eye().distanceTo(GarouAscensionScript.SPACE_MOON);
        double panelRatio = later.panel().height() / start.panel().height();
        // the apparent size goes as 1 / distance for the Moon and 1 / height for the panel
        assertEquals(cameraRatio, panelRatio, 0.01);
        assertTrue(cameraRatio < 1, "still closing in");
    }

    @Test
    void theApproachStartsWithTheMoonInTheMiddleAndFarAway() {
        GarouAscensionScript.Space start = onPanels(GarouAscensionScript.MOON_AT).space();
        GarouAscensionScript.Space match = onPanels(GarouAscensionScript.MATCH_AT).space();
        Vec3 toMoon = GarouAscensionScript.SPACE_MOON.subtract(start.eye()).normalize();
        Vec3 ahead = start.target().subtract(start.eye()).normalize();
        assertTrue(toMoon.dot(ahead) > 0.9999, "centred");
        assertTrue(start.eye().distanceTo(GarouAscensionScript.SPACE_MOON) > 7 * match.eye().distanceTo(GarouAscensionScript.SPACE_MOON));
    }

    @Test
    void withoutPanelsTheMoonCutStays3D() {
        Frame frame = GarouAscensionScript.frame(STAGE, GarouAscensionScript.MATCH_AT + 20, Float.NaN, java.util.List.of(), ASPECT);
        assertNull(frame.panel());
        assertEquals(1, frame.space().moonSky(), 1e-4);
    }
}
