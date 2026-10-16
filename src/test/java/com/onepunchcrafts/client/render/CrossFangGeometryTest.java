package com.onepunchcrafts.client.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrossFangGeometryTest {
    @Test
    void everyFangCrossesToTheOtherSideThenClosesOnTheImpactLikeAJaw() {
        for (int k = 0; k < CrossFangGeometry.FANGS; k++) {
            var start = CrossFangGeometry.fang(k, 0, CrossFangGeometry.IMPACT);
            var middle = CrossFangGeometry.fang(k, 0.5, CrossFangGeometry.IMPACT);
            var end = CrossFangGeometry.fang(k, 1, CrossFangGeometry.IMPACT);
            assertTrue(Math.signum(start.x()) != Math.signum(middle.x()), "fang " + k + " swings across");
            double startHeight = start.y() - CrossFangGeometry.IMPACT.y();
            double middleHeight = middle.y() - CrossFangGeometry.IMPACT.y();
            assertTrue(startHeight * middleHeight > 0 && Math.abs(middleHeight) < Math.abs(startHeight),
                    "fang " + k + " closes toward the impact's height from its own side (an open arc, not a loop)");
            assertEquals(CrossFangGeometry.IMPACT.x(), end.x(), 1e-9);
            assertEquals(CrossFangGeometry.IMPACT.y(), end.y(), 1e-9);
            assertEquals(CrossFangGeometry.IMPACT.z(), end.z(), 1e-9);
        }
        assertTrue(CrossFangGeometry.fangStart(0, CrossFangGeometry.IMPACT).x() < 0
                        && CrossFangGeometry.fangStart(2, CrossFangGeometry.IMPACT).x() > 0,
                "water from the left, wind from the right");
    }

    @Test
    void fangsBiteTheImpactInsteadOfReachingFromTheCaster() {
        // a fang starts close around the impact, not back at the caster's shoulders (that reads as a beam)
        for (int k = 0; k < CrossFangGeometry.FANGS; k++) {
            var start = CrossFangGeometry.fang(k, 0, CrossFangGeometry.IMPACT);
            double gap = Math.sqrt(Math.pow(start.x() - CrossFangGeometry.IMPACT.x(), 2)
                    + Math.pow(start.y() - CrossFangGeometry.IMPACT.y(), 2) + Math.pow(start.z() - CrossFangGeometry.IMPACT.z(), 2));
            assertTrue(gap < 2.3, "fang " + k + " starts " + gap + " from the impact");
            assertTrue(start.z() > 0.3, "fang " + k + " starts ahead of the body");
        }
    }

    @Test
    void fangsAreThickAtTheRootAndSharpAtTheTip() {
        assertTrue(CrossFangGeometry.fangWidth(0) > 5 * CrossFangGeometry.fangWidth(1));
    }

    @Test
    void theTwoHelixStrandsStayHalfATurnApart() {
        for (double p : new double[]{0, 0.5, 1}) {
            var water = CrossFangGeometry.helix(7, p, 0, 0.4);
            var wind = CrossFangGeometry.helix(7, p, 1, 0.4);
            assertTrue(Math.hypot(water.x() - wind.x(), water.z() - wind.z()) + Math.abs(water.y() - wind.y()) > 0.5,
                    "opposite sides of the axis at progress " + p);
        }
    }

    @Test
    void theWindIsCutIntoPiecesWithGaps() {
        int pieces = 0, gaps = 0;
        for (int i = 0; i <= 100; i++) {
            if (CrossFangGeometry.windPiece(3, i / 100.0)) pieces++;
            else gaps++;
        }
        assertTrue(pieces > 50 && gaps > 15, pieces + " cut, " + gaps + " gap");
    }

    @Test
    void eachBlowsMarkIsBiggerThanTheLast() {
        for (int i = 1; i < 6; i++)
            assertTrue(extent(i) > extent(i - 1) * 1.05, "blow " + i + ": " + extent(i) + " after " + extent(i - 1));
    }

    private static double extent(int blow) {
        double extent = 0;
        for (int s = 0; s <= 24; s++) {
            var p = CrossFangGeometry.blow(blow, 0, s / 24.0);
            extent = Math.max(extent, Math.sqrt(p.x() * p.x() + p.y() * p.y()));
        }
        return extent;
    }

    @Test
    void theHelixSpinsFasterAsTheAssaultSpeedsUp() {
        assertTrue(CrossFangGeometry.spin(1) > 2 * CrossFangGeometry.spin(0));
    }
}
