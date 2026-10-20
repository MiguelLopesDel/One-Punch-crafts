package com.onepunchcrafts.runtime.combat;

/**
 * Garou's basic string on the primary attack: jab, jab, then a finisher. Each blow thrown within
 * {@link #WINDOW_TICKS} of the previous one continues the string; a longer pause starts it over, and
 * after the finisher it starts over too. The finisher follows the direction held as it is thrown
 * ({@link Finisher}); none of the three is a technique of its own.
 */
public final class MartialString {
    /** How long after a punch the next one still continues the string (0.6 s). */
    public static final long WINDOW_TICKS = 12;
    /** Blows in the string; the last one is the finisher. */
    public static final int LENGTH = 3;

    private long lastPunch = Long.MIN_VALUE;
    private int next;

    /** Previewing a wind-up does not advance the string; a cancelled attack earns no finisher. */
    public int peek(long now) {
        return lastPunch == Long.MIN_VALUE || now < lastPunch || now - lastPunch > WINDOW_TICKS ? 0 : next;
    }

    /** Registers a punch thrown at `now` and returns its place in the string, from 0. */
    public int punch(long now) {
        int hit = peek(now);
        next = (hit + 1) % LENGTH;
        lastPunch = now;
        return hit;
    }

    /** Whether a blow at this place in the string is its finisher. */
    public static boolean isFinisher(int hit) {
        return hit == LENGTH - 1;
    }

    /** How the string ends, chosen by the direction held as the finisher is thrown. */
    public enum Finisher {
        /** Nothing held: a straight cross. */
        CROSS,
        /** Holding back: a side kick that drives the opponent away and opens space. */
        SIDE_KICK,
        /** Holding up (jump): an uppercut that launches the opponent into the air. */
        UPPERCUT;

        /** Up wins over back: launching is the commitment, backing off the default escape. */
        public static Finisher held(boolean back, boolean up) {
            if (up) return UPPERCUT;
            return back ? SIDE_KICK : CROSS;
        }
    }
}
