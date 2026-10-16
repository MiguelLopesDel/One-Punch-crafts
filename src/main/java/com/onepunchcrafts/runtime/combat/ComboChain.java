package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.api.Id;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * The techniques Garou has just thrown, for finishers that crown a combo. On Io, Nuclear Fission
 * Gravity Knuckle closed a chain of Water Stream, Exploding Heart Release and Whirlwind; here a finisher
 * grows with how many different techniques led up to it.
 */
public final class ComboChain {
    /** How far back a technique still counts as part of the combo. */
    public static final long WINDOW_TICKS = 8 * 20;
    /** At most this many earlier techniques add to the finisher. */
    public static final int MAX_COUNTED = 4;
    public static final double BONUS_PER_TECHNIQUE = 0.25;

    private record Use(Id technique, long at) {}

    private final Deque<Use> uses = new ArrayDeque<>();

    public void record(Id technique, long now) {
        uses.addLast(new Use(technique, now));
        while (uses.size() > 32) uses.removeFirst();
    }

    /** Different techniques, other than `finisher`, thrown within the window before `now`. */
    public int variety(Id finisher, long now) {
        Set<Id> seen = new HashSet<>();
        for (Use use : uses)
            if (now - use.at <= WINDOW_TICKS && !use.technique.equals(finisher)) seen.add(use.technique);
        return seen.size();
    }

    /** The finisher's multiplier for that variety: up to ×2 after four different techniques. */
    public static double bonus(int variety) {
        return 1 + BONUS_PER_TECHNIQUE * Math.min(Math.max(0, variety), MAX_COUNTED);
    }
}
