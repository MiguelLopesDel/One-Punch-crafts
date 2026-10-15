package com.onepunchcrafts.client.render;

import com.onepunchcrafts.client.render.GarouAscensionScript.Beat;
import com.onepunchcrafts.client.render.GarouAscensionScript.Frame;
import com.onepunchcrafts.client.render.GarouAscensionScript.Stage;
import com.onepunchcrafts.content.GarouContent;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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
        assertEquals(1070, GarouAscensionScript.BUILDUP, "under a minute");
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
        var before = at(GarouAscensionScript.MATCH_END).space();
        var after = at(GarouAscensionScript.PANEL_OUT_AT).space();
        assertNotNull(before);
        assertEquals(1, before.figure(), 1e-6);
        assertTrue(after.god().y > before.god().y, "he rises");
        assertEquals(0, before.point(), 1e-4);
        assertEquals(1, after.point(), 1e-4);
        assertEquals(1, after.moonSky(), 1e-4, "the deep blue sky of the page behind the Moon");
    }

    @Test
    void theCameraNeverCuts() {
        for (var panels : java.util.List.of(java.util.List.<GarouMoonPanels.Panel>of(), PANELS)) {
            Frame previous = GarouAscensionScript.frame(STAGE, 0, Float.NaN, panels, ASPECT);
            for (float t = 0.25f; t < GarouAscensionScript.BUILDUP + 60; t += 0.25f) {
                float release = GarouAscensionScript.BUILDUP;
                Frame frame = GarouAscensionScript.frame(STAGE, t, release, panels, ASPECT);
                assertTrue(Math.abs(frame.spaceMix() - previous.spaceMix()) < 0.1, "the picture jumped between world and space at " + t);
                if (frame.space() != null && previous.space() != null) {
                    Vec3 a = previous.space().target().subtract(previous.space().eye()).normalize();
                    Vec3 b = frame.space().target().subtract(frame.space().eye()).normalize();
                    double turn = Math.toDegrees(Math.acos(Math.min(1, a.dot(b))));
                    assertTrue(turn < 6, "the space camera turned " + turn + " degrees at " + t);
                }
                // (the world camera only has to hold together where the world can be seen)
                if (frame.spaceMix() < 0.95) {
                    var a = previous.shot();
                    var b = frame.shot();
                    double moved = a.position().distanceTo(b.position());
                    // a jump is judged against how far off the scene the camera is: far up, it moves fast
                    double away = b.position().distanceTo(STAGE.anchor());
                    assertTrue(moved < 5 + 0.1 * away, "the camera jumped " + moved + " blocks at " + t);
                    double turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(b.yaw() - a.yaw())) + Math.abs(b.pitch() - a.pitch());
                    // looking straight down, yaw spins freely: only judge it with the view off the vertical
                    if (Math.abs(b.pitch()) < 80) assertTrue(turn < 8, "the camera turned " + turn + " degrees at " + t);
                }
                previous = frame;
            }
        }
    }

    @Test
    void theShaderDrawsTheMoonInHisSkyAtItsSize() throws java.io.IOException {
        String shader = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/resources/assets/onepunchcrafts/shaders/program/garou_ascension.fsh"));
        var m = java.util.regex.Pattern.compile("const float R = ([0-9.]+);").matcher(shader);
        assertTrue(m.find());
        assertEquals(GarouAscensionScript.SKY_MOON_RADIUS, Double.parseDouble(m.group(1)), 0.0002);
    }

    @Test
    void atEachHandOverBothCamerasShareTheDronesView() {
        for (int at : new int[]{GarouAscensionScript.MOON_AT, GarouAscensionScript.ARRIVE_AT,
                GarouAscensionScript.ZOOM_OUT_AT, GarouAscensionScript.FALL_INTO_CLOUDS_AT}) {
            for (var panels : java.util.List.of(java.util.List.<GarouMoonPanels.Panel>of(), PANELS)) {
                Frame frame = GarouAscensionScript.frame(STAGE, at, Float.NaN, panels, ASPECT);
                assertEquals(0.5, frame.spaceMix(), 0.01, "dissolving at " + at);
                // the same drone's view: looking down on the diagonal at Garou's spot
                double drone = Math.toDegrees(GarouAscensionScript.DRONE_PITCH);
                assertEquals(drone, frame.shot().pitch(), 3, "the world camera's angle at " + at);
                var space = frame.space();
                Vec3 heading = space.target().subtract(space.eye()).normalize();
                Vec3 toSpot = GarouAscensionScript.SPACE_GAROU.subtract(space.eye()).normalize();
                assertTrue(heading.dot(toSpot) > Math.cos(Math.toRadians(3)), "the space camera looks at the spot at " + at);
                double below = 90 - Math.toDegrees(Math.acos(heading.dot(space.eye().normalize().scale(-1))));
                assertEquals(drone, below, 4, "the space camera's angle at " + at);
                assertTrue(space.eye().length() < 1.01, "close above Earth at " + at);
            }
        }
    }

    @Test
    void afterGodTheCameraComesDownToGarouAndALightLeadsItBackOut() {
        float held = GarouAscensionScript.RISE_OUT_AT - 1;
        var down = at(held).shot();
        // down at the drone's distance from him, at its angle
        double distance = down.position().distanceTo(STAGE.anchor());
        assertTrue(distance < GarouAscensionScript.DRONE_DISTANCE * 1.5, "down by him: " + distance);
        assertEquals(Math.toDegrees(GarouAscensionScript.DRONE_PITCH), down.pitch(), 3);
        assertEquals(1, at(GarouAscensionScript.BEAM_AT + 10).arrivalFlash(), 1e-4, "the beam out of him");
        assertNull(at(GarouAscensionScript.BEAM_AT).walk(), "nobody walks up to him");
    }

    @Test
    void godComesOutOfTheMoonAcrossTheMoonBeat() {
        assertNull(at(GarouAscensionScript.MOON_AT - GarouAscensionScript.VEIL_HALF - 1).space(), "still in the world, rising");
        var start = at(GarouAscensionScript.MATCH_END).space();
        var mid = at((GarouAscensionScript.MATCH_END + GarouAscensionScript.RISE_TO) / 2f).space();
        var done = at(GarouAscensionScript.RISE_TO).space();
        assertNotNull(start);
        assertEquals(0, start.emerge(), 1e-4, "nothing showing yet when the camera arrives");
        assertTrue(mid.emerge() > 0.2 && mid.emerge() < 0.9, "partway out");
        assertEquals(1, done.emerge(), 1e-4, "fully out by the end of the rise");
        assertNull(at(GarouAscensionScript.ARRIVE_AT + GarouAscensionScript.VEIL_HALF).space(), "back on the land");
    }

    @Test
    void theViewPullsOutToTheUniverseThenFallsBackToTheMoon() {
        var garou = at(GarouAscensionScript.ZOOM_OUT_AT - GarouAscensionScript.VEIL_HALF + 1).space();
        var galaxy = at(GarouAscensionScript.UNIVERSE_AT).space();
        var universe = at(GarouAscensionScript.WEB_AT + 10).space();
        var moon = at(GarouAscensionScript.FALL_AT - 1).space();
        assertTrue(garou.eye().length() < 1.01, "starts just above Garou's spot");
        assertTrue(galaxy.eye().distanceTo(galaxy.target()) > 1.0e5, "the whole galaxy in frame");
        assertEquals(1, galaxy.galaxy(), 1e-4);
        assertTrue(universe.eye().distanceTo(universe.target()) > 1.0e9, "out where the cosmic web fills the frame");
        assertEquals(1, universe.universe(), 1e-4);
        assertTrue(moon.target().distanceTo(GarouAscensionScript.SPACE_MOON) < 1e-3, "ends on the Moon");
        assertTrue(moon.eye().distanceTo(moon.target()) < 3, "close on its face");
        assertEquals(1, at(GarouAscensionScript.MOON_TEXT_AT + 20).moonText(), 1e-4);
        assertNotNull(at(GarouAscensionScript.FALL_AT + 10).space(), "after him down to Earth");
        assertNull(at(GarouAscensionScript.FALL_INTO_CLOUDS_AT + GarouAscensionScript.VEIL_HALF).space(), "onto the land");
    }

    @Test
    void theDiveBackInStartsWhereTheUniverseShotLeftOff() {
        var before = at(GarouAscensionScript.ZOOM_IN_AT - 0.01f).space();
        var after = at(GarouAscensionScript.ZOOM_IN_AT).space();
        double distance = after.eye().distanceTo(after.target());
        assertTrue(before.eye().distanceTo(after.eye()) < distance * 1.0e-4, "no jump in the camera");
    }

    @Test
    void amongTheGalaxiesTheZoomStartsSlowThenSpeedsUp() {
        float span = GarouAscensionScript.WEB_AT - GarouAscensionScript.UNIVERSE_AT;
        double previous = 0;
        double[] logs = new double[21];
        for (int i = 0; i <= 20; i++) {
            var space = at(GarouAscensionScript.UNIVERSE_AT + span * i / 20f).space();
            double distance = space.eye().distanceTo(space.target());
            assertTrue(distance >= previous, "the view only pulls out");
            previous = distance;
            logs[i] = Math.log10(distance);
        }
        // while the nearest galaxies appear one by one it barely moves; later it covers far more
        assertTrue(logs[4] - logs[2] < 0.5 * (logs[12] - logs[10]), "slow first, faster later");
        // and the speed never jumps
        for (int i = 2; i <= 20; i++) {
            double before = logs[i - 1] - logs[i - 2];
            double after = logs[i] - logs[i - 1];
            assertTrue(Math.abs(after - before) < 0.25, "no jump in speed at step " + i);
        }
    }

    @Test
    void theFlightOutPassesCloseByEachOuterPlanet() {
        for (int i = 0; i < GarouAscensionScript.PLANET_PASS_AT.length; i++) {
            int planet = i + 2;
            var space = at(GarouAscensionScript.PLANET_PASS_AT[i]).space();
            double distance = space.eye().distanceTo(GarouAscensionScript.planetAt(planet));
            double radius = GarouAscensionScript.PLANET_RADIUS[planet];
            assertTrue(distance < radius * 10 && distance > radius * 2, "beside planet " + planet + ": " + distance);
        }
        // and ends above it all, the Sun in sight
        var overview = at(GarouAscensionScript.SOLAR_OVERVIEW_AT - 0.01f).space();
        assertTrue(overview.eye().distanceTo(GarouAscensionScript.SPACE_SUN) > 25000);
    }

    @Test
    void theShaderDrawsThePlanetsWhereTheFlightGoes() throws java.io.IOException {
        String shader = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/resources/assets/onepunchcrafts/shaders/program/garou_ascension.fsh"));
        assertArrayEquals(GarouAscensionScript.PLANET_ORBIT, floats(shader, "orbit[7]"), 1e-6);
        assertArrayEquals(GarouAscensionScript.PLANET_PHASE, floats(shader, "phase[7]"), 1e-6);
        assertArrayEquals(GarouAscensionScript.PLANET_RADIUS, floats(shader, "radius[7]"), 1e-6);
    }

    /** The numbers of a `float name = float[7](...)` array in the shader. */
    private static double[] floats(String shader, String name) {
        int start = shader.indexOf("float " + name + " = float[7](");
        assertTrue(start >= 0, name + " not found in the shader");
        String list = shader.substring(shader.indexOf('(', start) + 1, shader.indexOf(')', start));
        return java.util.Arrays.stream(list.split(",")).mapToDouble(v -> Double.parseDouble(v.trim())).toArray();
    }

    @Test
    void theCameraLeavesThePlanetForTheMoon() {
        // risen off the planet, about to set off for the Moon
        var space = onPanels(GarouAscensionScript.DEPART_TO).space();
        Vec3 ahead = space.target().subtract(space.eye()).normalize();
        Vec3 toMoon = GarouAscensionScript.SPACE_MOON.subtract(space.eye()).normalize();
        double off = Math.toDegrees(Math.acos(Math.min(1, ahead.dot(toMoon))));
        assertTrue(off < 5, "looking at the Moon: " + off + " degrees off, eye " + space.eye());

    }

    @Test
    void godsLightLeadsTheCameraDownToEarth() {
        var early = at(GarouAscensionScript.PANEL_OUT_END + 4).streak();
        var late = at(GarouAscensionScript.ARRIVE_AT - 1).streak();
        assertNotNull(early);
        assertTrue(early.god());
        assertTrue(early.head() < 0.1 && late.head() > 0.95, "from the Moon down to Earth");
        var camera = at(GarouAscensionScript.ARRIVE_AT - 1).space();
        assertTrue(camera.eye().length() < 1.6, "right behind it, into the clouds over Earth");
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
        Vec3 right = ahead.cross(space.up()).normalize();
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
    void thePanelsDissolveOneIntoTheNextWithTheMoonHeldInPlace() {
        assertNull(onPanels(GarouAscensionScript.MOON_AT - 1).panel(), "still in Garou's sky");
        assertEquals(0, onPanels(GarouAscensionScript.MOON_AT + 1).panel().mix(), 1e-6, "the 3D Moon first");
        assertEquals(1, onPanels(GarouAscensionScript.MATCH_AT).panel().grade(), 1e-4, "colours turned by the match");
        assertEquals(1, onPanels(GarouAscensionScript.MATCH_END).panel().mix(), 1e-6, "the panel has taken over");
        for (int i = 1; i < 4; i++) {
            float at = GarouAscensionScript.PANEL_AT[i];
            var shot = onPanels(at + 1).panel();
            assertEquals(i - 1, shot.index());
            assertEquals(i, shot.next(), "panel " + (i + 1) + " dissolving in");
            // the two Moons in the same place on screen, the same size
            double[] a = GarouAscensionScript.moonOnScreen(PANELS.get(i - 1),
                    new GarouAscensionScript.PanelView(shot.centreX(), shot.centreY(), shot.height()), ASPECT);
            double[] b = GarouAscensionScript.moonOnScreen(PANELS.get(i),
                    new GarouAscensionScript.PanelView(shot.nextCentreX(), shot.nextCentreY(), shot.nextHeight()), ASPECT);
            for (int k = 0; k < 3; k++) assertEquals(a[k], b[k], Math.abs(a[k]) * 0.01 + 1e-3, "panel " + (i + 1) + " Moon " + k);
            assertEquals(i, onPanels(at + GarouAscensionScript.PANEL_BLEND + 0.5f).panel().index());
        }
        assertEquals(0, onPanels(GarouAscensionScript.PANEL_OUT_END).panel().mix(), 1e-6, "back to the 3D Moon");
        assertNull(onPanels(GarouAscensionScript.ARRIVE_AT).panel(), "on to Earth");
    }

    @Test
    void outOfThePanelsThe3DMoonSitsWhereTheLastOneDrawsIt() {
        Frame frame = onPanels(GarouAscensionScript.PANEL_OUT_AT + 1);
        GarouAscensionScript.Space space = frame.space();
        GarouAscensionScript.PanelShot shot = frame.panel();
        GarouMoonPanels.Panel last = PANELS.get(3);
        Vec3 toMoon = GarouAscensionScript.SPACE_MOON.subtract(space.eye());
        double silhouette = Math.asin(GarouAscensionScript.SPACE_MOON_RADIUS / toMoon.length());
        double a = last.aspect();
        double r = last.moonRadius() * a;
        // the top half of the drawn Moon's outline
        for (double angle = 0.3; angle <= Math.PI - 0.3; angle += 0.3) {
            double x = last.moonX() + Math.cos(angle) * r / a;
            double y = last.moonY() - Math.sin(angle) * r;
            double[] screen = panelToScreen(shot, last, x, y);
            Vec3 ray = worldRay(space, screen[0], screen[1]);
            double seen = Math.acos(Math.min(1, ray.dot(toMoon.normalize())));
            assertEquals(silhouette, seen, Math.toRadians(0.3), "the limb at " + angle);
        }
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
    void theApproachStartsFarAway() {
        GarouAscensionScript.Space start = onPanels(GarouAscensionScript.MOON_AT).space();
        GarouAscensionScript.Space match = onPanels(GarouAscensionScript.MATCH_AT).space();
        assertTrue(start.eye().distanceTo(GarouAscensionScript.SPACE_MOON) > 7 * match.eye().distanceTo(GarouAscensionScript.SPACE_MOON));
    }

    @Test
    void withoutPanelsTheMoonCutStays3D() {
        Frame frame = GarouAscensionScript.frame(STAGE, GarouAscensionScript.MATCH_AT + 20, Float.NaN, java.util.List.of(), ASPECT);
        assertNull(frame.panel());
        assertEquals(1, frame.space().moonSky(), 1e-4);
    }
}
