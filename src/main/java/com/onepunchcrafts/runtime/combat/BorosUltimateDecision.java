package com.onepunchcrafts.runtime.combat;

/**
 * When Boros commits to the Collapsing Star Roaring Cannon, which spends all of his energy and leaves him
 * unable to regrow. He fires it only when two things hold:
 * - he is losing: regrowing his body has been eating his energy, so he cannot win without the cannon;
 * - it is his last chance: he still has the cannon's minimum, but one more full rebuild would take him
 *   below it.
 * Low health alone means nothing while his energy can still rebuild him.
 */
public final class BorosUltimateDecision {
    /** How far back he remembers what regrowing cost him, in seconds. */
    public static final int MEMORY_SECONDS = 15;
    /** Regrowth spending in that memory that means he is losing: half a body's worth. */
    public static final double LOSING_SHARE = .5;

    private final double[] spent = new double[MEMORY_SECONDS];
    private final long[] second = new long[MEMORY_SECONDS];

    /** Energy spent regrowing his body (regeneration, rebuilding, blows absorbed). */
    public void regrew(long tick, double energy) {
        if (!(energy > 0)) return;
        long now = tick / 20;
        int slot = (int) Math.floorMod(now, (long) MEMORY_SECONDS);
        if (second[slot] != now) { second[slot] = now; spent[slot] = 0; }
        spent[slot] += energy;
    }

    public double recentlySpent(long tick) {
        long now = tick / 20;
        double total = 0;
        for (int i = 0; i < MEMORY_SECONDS; i++)
            if (now - second[i] < MEMORY_SECONDS && second[i] <= now) total += spent[i];
        return total;
    }

    public boolean losing(long tick, double maxHealth) {
        return recentlySpent(tick) >= BorosRegeneration.cost(maxHealth * LOSING_SHARE);
    }

    public static boolean lastChance(double energy, double minimum, double maxHealth) {
        return energy >= minimum && energy - BorosRegeneration.cost(maxHealth) < minimum;
    }

    public boolean fire(long tick, double energy, double minimum, double maxHealth) {
        return losing(tick, maxHealth) && lastChance(energy, minimum, maxHealth);
    }
}
