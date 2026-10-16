package com.onepunchcrafts.runtime.combat;

/**
 * How Garou earns Cosmic Fear in survival. It is not chosen: it is reached, as in the manga, at the
 * limit of a fight. Either he holds out for ten minutes in a running fight with Saitama, or, fully
 * monsterized, his life falls below 8% and there is a 10% chance the cosmic power answers. Once
 * awakened he transforms at once and may take the form up and put it down freely, until he dies.
 */
public final class CosmicAwakeningRules {
    private CosmicAwakeningRules() {}

    /** Ten minutes of fighting Saitama. */
    public static final long FIGHT_TICKS = 10 * 60 * 20;
    /** Without a blow traded for this long, the fight is over (and its time with it). */
    public static final long CONTACT_GAP = 30 * 20;
    /** Farther apart than this, they are not fighting. */
    public static final double FIGHT_RANGE = 350;
    /** The monsterization stage that counts as fully monsterized. */
    public static final int FULL_MONSTER_STAGE = 4;
    public static final double LOW_HEALTH = 0.08;
    public static final double LOW_HEALTH_CHANCE = 0.10;
    /** The fall below 8% has to come from someone's blow this recently (not a fall or the void). */
    public static final int RECENT_BLOW_TICKS = 100;

    /** Whether a fight whose last blow was at `lastContact` still runs at `now`. */
    public static boolean fightContinues(long lastContact, long now) {
        return now - lastContact <= CONTACT_GAP;
    }

    /** Whether a fight started at `start` has lasted the ten minutes by `now`. */
    public static boolean fightWon(long start, long now) {
        return now - start >= FIGHT_TICKS;
    }

    /** Whole minutes fought, for showing progress. */
    public static int minutes(long start, long now) {
        return (int) Math.max(0, Math.min(FIGHT_TICKS, now - start) / 1200);
    }

    /** Whether life just fell below the threshold (from at or above it): one roll per fall, not per tick. */
    public static boolean fellBelowLow(double previousRatio, double ratio) {
        return previousRatio >= LOW_HEALTH && ratio < LOW_HEALTH && ratio > 0;
    }

    /** The chance itself, given a uniform roll in [0, 1). */
    public static boolean answers(double roll) {
        return roll < LOW_HEALTH_CHANCE;
    }
}
