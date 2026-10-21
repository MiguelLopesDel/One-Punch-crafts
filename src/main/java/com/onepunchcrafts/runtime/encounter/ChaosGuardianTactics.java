package com.onepunchcrafts.runtime.encounter;

import java.util.List;

/**
 * How to fight Draconic Evolution's Chaos Guardian by its own rules:
 * - while its arena crystals live, it takes no damage, and a stable crystal only breaks to the guardian's
 *   own blows (they destabilize it), after which anyone can break it;
 * - the guardian only ever attacks players, so without someone drawing its attacks no crystal is ever
 *   destabilized;
 * - once the crystals are gone, anyone wears its shield down, but its health only takes players' blows and
 *   explosions.
 * The fighter draws the guardian's attacks onto himself (a decoy makes the guardian fight him), so he picks
 * the crystal nearest to himself and sticks with it: the guardian comes to him, not the other way around,
 * and chasing whichever crystal the guardian happens to be near would only send him back and forth.
 */
public final class ChaosGuardianTactics {
    private ChaosGuardianTactics() {}

    /** `id` must stay the same for a crystal over the whole fight. */
    public record Crystal(int id, double x, double y, double z, boolean unstable) {}

    public enum Move {
        /** No crystals in the way: fight the guardian itself, with explosive blows. */
        FIGHT,
        /** A crystal is unstable: go break it while the window lasts. */
        BREAK_CRYSTAL,
        /** Wait by a crystal while the guardian's attacks on him come to it. */
        GUARD_CRYSTAL,
        /** Crystals stand and nobody can draw the guardian's attacks: nothing to gain, leave it alone. */
        DISENGAGE
    }

    /** `crystal` is the id of the crystal to break or guard, -1 otherwise. */
    public record Plan(Move move, int crystal) {}

    /**
     * @param committed the crystal he is already guarding (-1 for none); he keeps it while it stands
     * @param provoking whether someone draws the guardian's attacks (his decoy, or a player)
     */
    public static Plan decide(boolean arena, List<Crystal> alive, boolean provoking, int committed,
                              double npcX, double npcY, double npcZ) {
        if (!arena || alive.isEmpty()) return new Plan(Move.FIGHT, -1);
        Crystal unstable = nearest(alive, true, npcX, npcY, npcZ);
        if (unstable != null) return new Plan(Move.BREAK_CRYSTAL, unstable.id());
        if (!provoking) return new Plan(Move.DISENGAGE, -1);
        for (Crystal crystal : alive) if (crystal.id() == committed) return new Plan(Move.GUARD_CRYSTAL, committed);
        return new Plan(Move.GUARD_CRYSTAL, nearest(alive, false, npcX, npcY, npcZ).id());
    }

    private static Crystal nearest(List<Crystal> crystals, boolean unstableOnly, double x, double y, double z) {
        Crystal best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Crystal crystal : crystals) {
            if (unstableOnly && !crystal.unstable()) continue;
            double dx = crystal.x() - x, dy = crystal.y() - y, dz = crystal.z() - z, distance = dx * dx + dy * dy + dz * dz;
            if (distance < bestDistance) { bestDistance = distance; best = crystal; }
        }
        return best;
    }
}
