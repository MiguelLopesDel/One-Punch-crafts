package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class OrbitTableFlipTest {
    private static final SeriousTableFlip.Plan PLAN = SeriousTableFlip.Plan.ahead(0.5, 64, 0.5, 1, 0, 42);
    private static final int LAYERS = SeriousTableFlip.MAX_DEPTH / SeriousTableFlip.BAND;

    /** Flat ground solid below y 64, held to the deepest layer. */
    private static SeriousTableFlip.Fracture held() {
        var fracture = new SeriousTableFlip.Fracture(PLAN);
        for (int k = 1; k <= LAYERS; k++) {
            List<int[]> blocks = new ArrayList<>();
            for (int[] c : SeriousTableFlip.columns(PLAN))
                for (int y = 64 - SeriousTableFlip.MAX_DEPTH; y < 64; y++) {
                    long key = SeriousTableFlip.fragmentOf(PLAN, c[0], y, c[1]);
                    if (SeriousTableFlip.taken(PLAN, key, k) && !SeriousTableFlip.taken(PLAN, key, k - 1))
                        blocks.add(new int[]{c[0], y, c[1]});
                }
            fracture.add(blocks.toArray(int[][]::new));
        }
        return fracture;
    }

    @Test
    void theArcTakesSevenMinutesAndTopsOutInSpace() {
        assertEquals(8400, OrbitTableFlip.FALL_TICKS);
        assertEquals(0, OrbitTableFlip.altitude(0), 1e-9);
        assertEquals(1, OrbitTableFlip.altitude(OrbitTableFlip.FALL_TICKS / 2.0), 1e-9);
        assertEquals(0, OrbitTableFlip.altitude(OrbitTableFlip.FALL_TICKS), 1e-9);
        assertEquals(0, OrbitTableFlip.space(OrbitTableFlip.DEPART_TICK), 1e-9, "a blue sky when they arrive");
        assertEquals(1, OrbitTableFlip.space(OrbitTableFlip.FALL_TICKS / 2.0), 1e-9, "black at the top");
        assertEquals(OrbitTableFlip.SPACE_GRAVITY, OrbitTableFlip.gravity(OrbitTableFlip.FALL_TICKS / 2.0), 1e-9);
        assertEquals(1, OrbitTableFlip.gravity(OrbitTableFlip.RETURN_TICK), 1e-9, "normal gravity by the reentry");
    }

    @Test
    void theFireIsOnTheWayDownBeforeTheReturnAndNeverGoingUp() {
        for (int t = 0; t < OrbitTableFlip.FALL_TICKS / 2; t += 20) assertEquals(0, OrbitTableFlip.heat(t), 1e-9);
        assertTrue(OrbitTableFlip.heat(OrbitTableFlip.RETURN_TICK - OrbitTableFlip.FIRE_LEAD / 2) > 0.5,
                "burning before the riders come back");
        assertTrue(OrbitTableFlip.heat(OrbitTableFlip.RETURN_TICK) > 0.8, "the return happens inside the fire");
    }

    @Test
    void theFallBackTakesAboutFiveSecondsFromTheReturnHeight() {
        assertTrue(OrbitTableFlip.RETURN_LEAD > 80 && OrbitTableFlip.RETURN_LEAD < 140, "lead " + OrbitTableFlip.RETURN_LEAD);
        assertTrue(OrbitTableFlip.fall(OrbitTableFlip.RETURN_LEAD) <= -OrbitTableFlip.DESCENT_HEIGHT);
        assertTrue(OrbitTableFlip.fall(OrbitTableFlip.RETURN_LEAD - 1) > -OrbitTableFlip.DESCENT_HEIGHT);
        assertEquals(0, OrbitTableFlip.fall(0), 1e-9);
        // each tick moves about as far as an entity falling from that start speed
        double v = -1.0, y = 0;
        for (int t = 0; t < 60; t++) { v = (v - SeriousTableFlip.GRAVITY) * 0.98; y += v; }
        assertEquals(y, OrbitTableFlip.fall(60), 6, "close to vanilla's fall");
    }

    @Test
    void piecesGoOutOfSightUpAndComeBackDownOverTheHole() {
        var fracture = held();
        var layout = new OrbitTableFlip.Layout(fracture);
        for (var f : fracture.fragments()) {
            var high = OrbitTableFlip.ascent(PLAN, f, OrbitTableFlip.VANISH_TICK - 1);
            assertTrue(high.y() > 64 + 600, "gone up out of sight: " + high.y());
            assertNull(OrbitTableFlip.seen(PLAN, layout, f, OrbitTableFlip.FALL_TICKS / 2.0));
            var back = OrbitTableFlip.descent(PLAN, layout, f, OrbitTableFlip.RETURN_TICK);
            assertEquals(f.py() + layout.spread(f)[1] + OrbitTableFlip.DESCENT_HEIGHT, back.y(), 1e-6);
            assertTrue(Math.hypot(back.x() - PLAN.cx(), back.z() - PLAN.cz()) < SeriousTableFlip.RADIUS * (1 + OrbitTableFlip.SPREAD) + 2,
                    "comes down around the hole");
        }
    }

    @Test
    void theIslandsAreTheBigPiecesSpreadApartAndBarelyOverlapping() {
        var fracture = held();
        var layout = new OrbitTableFlip.Layout(fracture);
        int islands = 0, blocks = 0, clashes = 0;
        Set<Long> placed = new HashSet<>();
        Map<Integer, double[]> centres = new HashMap<>();
        for (var f : fracture.fragments()) {
            if (!layout.isIsland(f)) continue;
            islands++;
            double cx = 0, cz = 0;
            for (int i : f.blocks()) {
                int[] b = fracture.block(i);
                int[] at = layout.island(f, 3, b[0], b[1], b[2]);
                assertTrue(at[1] > OrbitTableFlip.ARENA_Y - OrbitTableFlip.DROP_BELOW + 8 && at[1] < 250, "inside the arena: " + at[1]);
                assertTrue(Math.abs(at[0] - 3 * OrbitTableFlip.ARENA_SPACING) < 200 && Math.abs(at[2]) < 200);
                if (!placed.add(((long) at[0] << 40) ^ ((long) at[1] << 20) ^ at[2])) clashes++;
                blocks++;
                cx += at[0];
                cz += at[2];
            }
            centres.put(f.id(), new double[]{cx / f.blocks().length, cz / f.blocks().length});
        }
        assertTrue(islands >= 30, "islands " + islands);
        assertTrue(blocks > fracture.blockCount() * 0.6, "most of the slab is walkable: " + blocks + "/" + fracture.blockCount());
        assertTrue(clashes < blocks * 0.03, "clashes " + clashes + "/" + blocks);
        // a home mapped back lands over the disc, high up
        double[] home = OrbitTableFlip.home(PLAN, 3, 3 * OrbitTableFlip.ARENA_SPACING + 10, OrbitTableFlip.ARENA_Y + 2, -5);
        assertEquals(PLAN.cx() - 0.5 + 10, home[0], 1);
        assertEquals(64 + OrbitTableFlip.DESCENT_HEIGHT + 2, home[1], 1e-9);
    }
}
