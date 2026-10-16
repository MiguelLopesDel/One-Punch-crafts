package com.onepunchcrafts.runtime.combat;

/**
 * The God Slayer Instant Attack's rules, each taken from how Garou uses it in the manga:
 * <ul>
 * <li><b>No one gets out</b> (debut against Flashy Flash and Platinum Sperm at once): whoever the storm
 * strikes is held where they stand; slipping away, by any dash or teleport, snaps them back into the
 * storm and earns them an extra blow. While held, only a barrage of their own can be started.</li>
 * <li><b>Driven into the ground</b> (against Saitama, after an axe kick put him down): someone already in
 * the air or just launched is pounded down and pinned to the ground; the finish buries them there
 * instead of throwing them off.</li>
 * <li><b>Barrage against barrage</b> (Saitama answers it with Consecutive Normal Punches): when the storm
 * meets another barrage, the stronger one breaks the other.</li>
 * </ul>
 */
public final class GodSlayerRules {
    private GodSlayerRules() {}

    /** How long one blow holds its target, in ticks: past the gap to the next blow. */
    public static final int HOLD_TICKS = 6;
    /** How far a held target may drift (squared blocks) before it counts as getting away. */
    public static final double ESCAPE_DRIFT_SQ = 0.75 * 0.75;
    /** At most one punishing blow per this many ticks, however often someone tries. */
    public static final int PUNISH_GAP = 5;
    /** How long a launching blow (uppercut, side kick, cross) leaves its target open to being pinned. */
    public static final int LAUNCH_TICKS = 30;
    /** How long the buried stay stuck after the finish. */
    public static final int BURIED_AFTER_FINISH = 20;

    /** Whether the held target has moved far enough from its hold to count as an escape. */
    public static boolean escaped(double driftSq) {
        return driftSq > ESCAPE_DRIFT_SQ;
    }

    /** Whether a target can be pounded into the ground: in the air, or just launched by a blow. */
    public static boolean pinnable(boolean airborne, long launchedUntil, long now) {
        return airborne || now <= launchedUntil;
    }

    public static boolean punishReady(long lastPunish, long now) {
        return now - lastPunish >= PUNISH_GAP;
    }

    public enum Clash { STORM_WINS, OTHER_WINS, BOTH_BREAK }

    /**
     * The storm's strength against another barrage's. Saitama's Consecutive Normal Punches are infinite;
     * a God Slayer's is its user's form multiplier; a weak barrage's is zero.
     */
    public static Clash clash(double storm, double other) {
        if (storm == other) return Clash.BOTH_BREAK;
        return storm > other ? Clash.STORM_WINS : Clash.OTHER_WINS;
    }
}
