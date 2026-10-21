package com.onepunchcrafts.runtime.combat;

/**
 * Boros came to Earth looking for a worthy opponent: within his reach he always goes for the strongest one
 * and ignores the small fry, even when they hit him.
 */
public final class BorosRivalry {
    private BorosRivalry() {}

    /** How far he looks for a rival in sight, in blocks. */
    public static final double RADIUS = 48;
    /**
     * How far he senses a strong opponent, sight or not: Boros senses energy ("I can sense no limit to his
     * energy"), so a boss circling far over its island still draws him. A cylinder: SENSE_RADIUS across,
     * SENSE_HEIGHT up and down.
     */
    public static final double SENSE_RADIUS = 192, SENSE_HEIGHT = 1000;
    /** How far across an opponent may get before he lets it go (vertically, SENSE_HEIGHT). */
    public static final double HOLD_RADIUS = 256;

    public static boolean sensed(double dx, double dy, double dz) {
        return dx * dx + dz * dz <= SENSE_RADIUS * SENSE_RADIUS && Math.abs(dy) <= SENSE_HEIGHT;
    }

    public static boolean held(double dx, double dy, double dz) {
        return dx * dx + dz * dz <= HOLD_RADIUS * HOLD_RADIUS && Math.abs(dy) <= SENSE_HEIGHT;
    }
    /** A new rival must be this much stronger to pull him off the current one (no flip-flopping between equals). */
    public static final double SWITCH_MARGIN = 1.25;

    /**
     * How strong a creature looks to him: how much it takes to bring down (health, with armor making it
     * tougher) plus how hard it hits. Saitama outranks everything.
     */
    public static double power(double maxHealth, double armor, double attack, boolean saitama) {
        if (saitama) return Double.POSITIVE_INFINITY;
        double toughness = Math.max(0, maxHealth) * (1 + Math.max(0, Math.min(armor, 30)) / 20);
        return toughness + Math.max(0, attack) * 20;
    }

    /** Whether he leaves his current opponent for this candidate. */
    public static boolean prefer(double candidate, double current) {
        if (Double.isNaN(candidate)) return false;
        if (Double.isNaN(current)) return true;
        if (Double.isInfinite(current)) return false;
        return candidate > current * SWITCH_MARGIN;
    }
}
