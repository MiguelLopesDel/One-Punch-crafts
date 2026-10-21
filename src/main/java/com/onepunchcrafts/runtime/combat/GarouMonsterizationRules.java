package com.onepunchcrafts.runtime.combat;

/** Gameplay stages, not official names or a universal limiter-removal formula. */
public final class GarouMonsterizationRules {
    public static final int MAX_PROGRESS = 300;
    private static final int[] THRESHOLDS = {0, 30, 90, 180, 300};
    /** Maximum health per stage: human, then the four monster stages. */
    private static final double[] HEALTH = {200_000, 8_000_000, 25_000_000, 60_000_000, 120_000_000};
    private static final double[] SPEED = {0.22, 0.28, 0.34, 0.40, 0.46};
    private static final double[] ATTACKSPEED = {12, 14, 16, 18, 20};
    private static final double[] STABILITY = {0.1, 0.3, 0.55, 0.65, 0.75};
    /** Multiplies every Garou blow but the Serious ones. */
    private static final double[] STRENGTH = {1, 3, 8, 20, 50};
    /** Share of the damage taken off by the carapace from the second stage on. */
    private static final double[] RESISTANCE = {0, 0, 0.2, 0.25, 0.3};
    /**
     * A transformation's own regeneration: seconds to refill the whole life out of combat, food or no
     * food (0: none; the human form heals by hunger alone, as a player). In combat, half as fast.
     */
    private static final double[] REFILL_SECONDS = {0, 120, 90, 75, 60};
    /** Cosmic Fear refills in half a minute out of combat, and not at all under blows: fifty Serious
     * Punches in a row must still bring it down. */
    public static final double COSMIC_REFILL_SECONDS = 30;
    /** Hit this recently, Garou is in combat. */
    public static final int COMBAT_TICKS = 100;
    private static final double[] HEATRESISTANCE = {0, 0.1, 0.2, 0.3, 0.4};
    /** Cosmic Fear: far beyond Boros, near Saitama; fifty Serious Punches bring it down. */
    public static final double COSMIC_HEALTH = 1_000_000_000;
    public static final double COSMIC_STRENGTH = 200;
    public static final double COSMIC_RESISTANCE = 0.5;
    public static final int SERIOUS_HITS_TO_FELL_COSMIC = 50;
    /** A vanilla player's maximum health: vanilla healing is scaled by Garou's own against it. */
    public static final double VANILLA_PLAYER_HEALTH = 20;

    private GarouMonsterizationRules() {}

    /** Vanilla healing (food, potions, apples), scaled to Garou's size: the same share of his life as a player's. */
    public static double vanillaHeal(double amount, double maxHealth) {
        return amount * Math.max(1, maxHealth / VANILLA_PLAYER_HEALTH);
    }

    /** What remains of the health when the maximum changes: the same share of it. */
    public static double rescaledHealth(double health, double oldMax, double newMax) {
        if (!(oldMax > 0) || !(newMax > 0) || !Double.isFinite(health)) return newMax;
        return Math.max(0, Math.min(newMax, health / oldMax * newMax));
    }

    public static int stage(int progress) {
        int result = 0;
        for (int i = 1; i < THRESHOLDS.length; i++) if (progress >= THRESHOLDS[i]) result = i;
        return result;
    }
    public static double health(int stage) { return HEALTH[clamp(stage)]; }
    public static double speed(int stage) { return SPEED[clamp(stage)]; }
    public static double attackSpeed(int stage) { return ATTACKSPEED[clamp(stage)]; }
    public static double stability(int stage) { return STABILITY[clamp(stage)]; }
    public static double strength(int stage) { return STRENGTH[clamp(stage)]; }
    /** Share of maximum health regenerated per second by the form (not counting hunger). */
    public static double regeneration(int stage, boolean cosmic, boolean inCombat) {
        if (cosmic) return inCombat ? 0 : 1 / COSMIC_REFILL_SECONDS;
        double seconds = REFILL_SECONDS[clamp(stage)];
        if (seconds <= 0) return 0;
        return (inCombat ? 0.5 : 1) / seconds;
    }
    public static double resistance(int stage) { return RESISTANCE[clamp(stage)]; }

    /** Saitama Mode (copying him, a cosmic-form ability) strengthens the cosmic form by this much. */
    public static final double SAITAMA_MODE_COSMIC = 1.13;

    /**
     * How much stronger Garou's blows are in a form (every blow but the Serious ones): the cosmic
     * form's, with Saitama Mode on top, else the stage's.
     */
    public static double formStrength(int stage, boolean cosmic, boolean saitamaMode) {
        if (cosmic) return COSMIC_STRENGTH * (saitamaMode ? SAITAMA_MODE_COSMIC : 1);
        return strength(stage);
    }
    public static double heatResistance(int stage) { return HEATRESISTANCE[clamp(stage)]; }
    public static int threshold(int stage) { return THRESHOLDS[clamp(stage)]; }
    private static int clamp(int stage) { return Math.max(0, Math.min(4, stage)); }
}
