package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SeriousTableFlipTest {
    private static final SeriousTableFlip.Plan PLAN = SeriousTableFlip.Plan.ahead(0.5, 64, 0.5, 1, 0, 42);
    private static final int LAYERS = SeriousTableFlip.MAX_DEPTH / SeriousTableFlip.BAND;

    /** The blocks a layer adds to flat ground (solid below y 64), as the server reads them. */
    private static int[][] layer(SeriousTableFlip.Plan plan, int layers) {
        List<int[]> blocks = new ArrayList<>();
        for (int[] c : SeriousTableFlip.columns(plan))
            for (int y = 64 - SeriousTableFlip.MAX_DEPTH; y < 64; y++) {
                long key = SeriousTableFlip.fragmentOf(plan, c[0], y, c[1]);
                if (SeriousTableFlip.taken(plan, key, layers) && !SeriousTableFlip.taken(plan, key, layers - 1))
                    blocks.add(new int[]{c[0], y, c[1]});
            }
        return blocks.toArray(int[][]::new);
    }

    private static SeriousTableFlip.Fracture held(int layers) {
        var fracture = new SeriousTableFlip.Fracture(PLAN);
        for (int k = 1; k <= layers; k++) fracture.add(layer(PLAN, k));
        return fracture;
    }

    @Test
    void theDiscIsAHundredAcrossAheadOfSaitamaAndLeavesHisFeetOut() {
        assertFalse(SeriousTableFlip.inDisc(PLAN, 0, 0), "he stands outside the near edge");
        assertTrue(SeriousTableFlip.inDisc(PLAN, 2, 0), "the near edge is within reach");
        assertTrue(SeriousTableFlip.inDisc(PLAN, 100, 0));
        assertFalse(SeriousTableFlip.inDisc(PLAN, -2, 0), "nothing behind him lifts");
        assertTrue(SeriousTableFlip.inDisc(PLAN, 51, 49) && !SeriousTableFlip.inDisc(PLAN, 51, 51));
    }

    @Test
    void holdingLongerTakesMoreLayersUpToTheMaximum() {
        assertEquals(1, SeriousTableFlip.layersAt(0), "a tap takes one layer");
        assertEquals(1, SeriousTableFlip.layersAt(SeriousTableFlip.GRIP_TICKS + SeriousTableFlip.LAYER_TICKS - 1));
        assertEquals(2, SeriousTableFlip.layersAt(SeriousTableFlip.GRIP_TICKS + SeriousTableFlip.LAYER_TICKS));
        assertEquals(LAYERS, SeriousTableFlip.layersAt(10_000));
        assertEquals(SeriousTableFlip.MAX_DEPTH, SeriousTableFlip.depth(LAYERS));
    }

    @Test
    void theSlabIsALensDeepestInTheMiddleAndAlwaysTakesTheTopLayer() {
        long middle = SeriousTableFlip.fragmentOf(PLAN, 51, 64 - SeriousTableFlip.MAX_DEPTH + 1, 0);
        long rim = SeriousTableFlip.fragmentOf(PLAN, 3, 64 - SeriousTableFlip.MAX_DEPTH + 1, 0);
        assertTrue(SeriousTableFlip.taken(PLAN, middle, LAYERS), "held to the end, the middle goes all the way down");
        assertFalse(SeriousTableFlip.taken(PLAN, rim, LAYERS), "the rim stays shallow");
        assertFalse(SeriousTableFlip.taken(PLAN, middle, 1), "a tap takes only the top layer");
        for (int[] c : SeriousTableFlip.columns(PLAN)) {
            assertTrue(SeriousTableFlip.taken(PLAN, SeriousTableFlip.fragmentOf(PLAN, c[0], 63, c[1]), 1), "top layer everywhere");
            assertTrue(SeriousTableFlip.taken(PLAN, SeriousTableFlip.fragmentOf(PLAN, c[0], 70, c[1]), 1), "what stands on it");
        }
    }

    @Test
    void layersOnlyAddWholeFragmentsAndEveryBlockHasOne() {
        var fracture = held(LAYERS);
        boolean[] seen = new boolean[fracture.blockCount()];
        for (var f : fracture.fragments()) {
            long key = SeriousTableFlip.fragmentOf(PLAN, fracture.block(f.blocks()[0])[0], fracture.block(f.blocks()[0])[1],
                    fracture.block(f.blocks()[0])[2]);
            for (int i : f.blocks()) {
                assertFalse(seen[i], "block in two fragments");
                seen[i] = true;
                int[] b = fracture.block(i);
                assertEquals(key, SeriousTableFlip.fragmentOf(PLAN, b[0], b[1], b[2]), "one fragment, one site");
            }
        }
        for (boolean b : seen) assertTrue(b, "block in no fragment");
        // the fragments of the first layers are the same whether or not more were held
        var early = held(2).fragments();
        for (int i = 0; i < early.size(); i++) {
            assertArrayEquals(early.get(i).blocks(), fracture.fragments().get(i).blocks());
            assertEquals(early.get(i).vy(), fracture.fragments().get(i).vy());
        }
        assertTrue(fracture.fragments().size() < 2500, "few enough to draw: " + fracture.fragments().size());
        assertTrue(fracture.blockCount() > 60_000, "a deep slab: " + fracture.blockCount());
    }

    @Test
    void atTheLiftEveryFragmentIsWhereItsBlocksWere() {
        var fragment = held(1).fragments().get(7);
        var pose = SeriousTableFlip.pose(PLAN, fragment, 0);
        assertEquals(fragment.px(), pose.x(), 1e-9);
        assertEquals(fragment.py(), pose.y(), 1e-9);
        assertEquals(fragment.pz(), pose.z(), 1e-9);
        assertEquals(1, pose.qw(), 1e-9);
    }

    @Test
    void thePlateSwingsUpOnSaitamasSideAndStaysWholeUntilTheBreak() {
        var fragments = held(1).fragments();
        var near = fragments.stream().min((a, b) -> Double.compare(a.px(), b.px())).orElseThrow();
        var far = fragments.stream().max((a, b) -> Double.compare(a.px(), b.px())).orElseThrow();
        double t = SeriousTableFlip.BREAK_TICK;
        var nearPose = SeriousTableFlip.pose(PLAN, near, t);
        var farPose = SeriousTableFlip.pose(PLAN, far, t);
        assertTrue(nearPose.y() - near.py() > 60, "the near edge swings high: " + (nearPose.y() - near.py()));
        assertTrue(nearPose.y() > farPose.y() + 40, "tilted toward the far side");
        double rest = Math.sqrt(Math.pow(near.px() - far.px(), 2) + Math.pow(near.py() - far.py(), 2)
                + Math.pow(near.pz() - far.pz(), 2));
        double moved = Math.sqrt(Math.pow(nearPose.x() - farPose.x(), 2) + Math.pow(nearPose.y() - farPose.y(), 2)
                + Math.pow(nearPose.z() - farPose.z(), 2));
        assertEquals(rest, moved, 1e-6, "rigid until the break");
    }

    @Test
    void theRubbleRainsDownAheadOfSaitamaAndStaysNearTheThrow() {
        var fragments = held(LAYERS).fragments();
        int[] landings = new int[fragments.size()];
        double[] distances = new double[fragments.size()];
        for (int i = 0; i < fragments.size(); i++) {
            var f = fragments.get(i);
            landings[i] = SeriousTableFlip.landing(PLAN, f, 0, (x, z) -> 64);
            assertTrue(landings[i] < SeriousTableFlip.MAX_FLIGHT_TICKS, "lands within the flight");
            var p = SeriousTableFlip.pose(PLAN, f, landings[i]);
            distances[i] = Math.hypot(p.x() - 0.5, p.z() - 0.5);
            assertTrue(p.x() > 2, "nothing falls on or behind him: " + p.x());
        }
        Arrays.sort(landings);
        Arrays.sort(distances);
        assertTrue(landings[0] > 40, "a real flight before the first lands: " + landings[0]);
        // within the chunks a player around Saitama keeps loaded
        assertTrue(distances[distances.length * 9 / 10] < 170, "the rubble stays in reach: " + distances[distances.length * 9 / 10]);
    }

    @Test
    void aCarriedPointTurnsWithTheFragment() {
        var fragment = held(1).fragments().get(3);
        var pose = SeriousTableFlip.pose(PLAN, fragment, 60);
        double[] pivot = pose.carry(fragment, fragment.px(), fragment.py(), fragment.pz());
        assertEquals(pose.x(), pivot[0], 1e-9);
        double[] off = pose.carry(fragment, fragment.px() + 1, fragment.py(), fragment.pz());
        assertEquals(1, Math.sqrt(Math.pow(off[0] - pivot[0], 2) + Math.pow(off[1] - pivot[1], 2)
                + Math.pow(off[2] - pivot[2], 2)), 1e-9, "a rotation keeps lengths");
    }
}
