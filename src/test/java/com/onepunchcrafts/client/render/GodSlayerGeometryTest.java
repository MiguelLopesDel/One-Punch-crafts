package com.onepunchcrafts.client.render;

import com.onepunchcrafts.content.GarouContent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GodSlayerGeometryTest {
    @Test
    void aBlowsMarksOverlapTheNextOnlyFaintly() {
        // dozens of attacks at once: the previous blow is still there, but faint, so it never smears
        double atNext = GodSlayerGeometry.fade(GarouContent.GOD_SLAYER_SPACING);
        assertTrue(atNext > 0 && atNext < 0.2, "previous blow at the next one: " + atNext);
        assertTrue(GodSlayerGeometry.fade(0) == 1);
    }

    @Test
    void theStormThickensAsItGoesOn() {
        assertTrue(GodSlayerGeometry.crescentsFor(GarouContent.GOD_SLAYER_BLOWS - 1) > GodSlayerGeometry.crescentsFor(0));
        assertTrue(GodSlayerGeometry.speedLinesFor(GarouContent.GOD_SLAYER_BLOWS - 1) > GodSlayerGeometry.speedLinesFor(0));
    }

    @Test
    void crescentsStayCloseAroundTheirTargetAndDifferPerSeed() {
        for (int seed = 0; seed < 50; seed++)
            for (int i = 0; i <= 10; i++) {
                var p = GodSlayerGeometry.crescent(seed, i / 10.0);
                double r = Math.sqrt(p.x() * p.x() + p.y() * p.y() + p.z() * p.z());
                assertTrue(r < 1.2, "seed " + seed + " stays near its target: " + r);
            }
        var a = GodSlayerGeometry.crescent(1, 0.5);
        var b = GodSlayerGeometry.crescent(2, 0.5);
        assertTrue(Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()) + Math.abs(a.z() - b.z()) > 0.05, "angles vary");
    }

    @Test
    void theFinishingRingRacesOutPastTheStorm() {
        double start = GodSlayerGeometry.ring(0, 0, 0, GarouContent.GOD_SLAYER_RADIUS).x();
        var late = GodSlayerGeometry.ring(0, 0, 8, GarouContent.GOD_SLAYER_RADIUS);
        assertTrue(Math.abs(start) < 1);
        assertTrue(Math.hypot(late.x(), late.z()) > GarouContent.GOD_SLAYER_RADIUS * 0.9);
    }
}
