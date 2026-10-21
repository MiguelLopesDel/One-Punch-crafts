package com.onepunchcrafts.runtime.encounter;

/**
 * Keeps an NPC from looking lost in a boss fight that is going nowhere: when the fight stops making
 * progress for a while, it tells the NPC to try something else, and after a few tries to give up for now.
 */
public final class EncounterStallGuard {
    /** Ticks without progress before trying something else (30 s). */
    public static final int STALL_TICKS = 600;
    /** Tries without progress before giving up on this boss for now. */
    public static final int MAX_TRIES = 3;

    public enum Verdict { KEEP_GOING, TRY_ELSE, GIVE_UP }

    private long lastProgress = Long.MIN_VALUE;
    private int lastMeasure = Integer.MIN_VALUE, tries;

    /**
     * @param measure what should go down as the fight progresses (the crystals still standing, for example)
     */
    public Verdict check(long now, int measure) {
        if (lastProgress == Long.MIN_VALUE || measure < lastMeasure) {
            if (lastProgress != Long.MIN_VALUE) tries = 0;
            lastProgress = now;
            lastMeasure = measure;
            return Verdict.KEEP_GOING;
        }
        lastMeasure = Math.min(lastMeasure, measure);
        if (now - lastProgress < STALL_TICKS) return Verdict.KEEP_GOING;
        lastProgress = now;
        return ++tries >= MAX_TRIES ? Verdict.GIVE_UP : Verdict.TRY_ELSE;
    }
}
