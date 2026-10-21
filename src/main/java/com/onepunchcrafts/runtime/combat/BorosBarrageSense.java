package com.onepunchcrafts.runtime.combat;

/**
 * Boros notices when he is being hammered without pause: standing in a barrage only burns the energy that
 * regrows him, so he breaks contact instead. It also tells when the blows have stopped, which is when he
 * can charge the Collapsing Star Roaring Cannon without being torn apart mid-charge.
 */
public final class BorosBarrageSense {
    /** Blows within this many ticks count as one barrage. */
    public static final int WINDOW = 30;
    /** This many blows in the window, or this share of his health, is a barrage. */
    public static final int HITS = 4;
    public static final double SHARE = .35;
    /** Ticks without a blow before the barrage is over. */
    public static final int QUIET = 20;
    /** Ticks between escapes, so one barrage does not keep him backstepping forever. */
    public static final int ESCAPE_COOLDOWN = 40;
    /** After breaking off, he keeps out of reach this long, renewed while the blows keep coming. */
    public static final int KEEP_AWAY = 60;
    /** Out of reach: past the Consecutive Normal Punches' 12 blocks. */
    public static final double SAFE_DISTANCE = 14;

    private final long[] ticks = new long[16];
    private final double[] damage = new double[16];
    private int next;
    private long lastHit = Long.MIN_VALUE / 2, nextEscape = Long.MIN_VALUE / 2, keepAwayUntil = Long.MIN_VALUE / 2;

    public void hit(long tick, double amount) {
        ticks[next] = tick;
        damage[next] = Math.max(0, amount);
        next = (next + 1) % ticks.length;
        lastHit = tick;
    }

    public boolean hammered(long now, double maxHealth) {
        int hits = 0;
        double total = 0;
        for (int i = 0; i < ticks.length; i++) {
            if (damage[i] <= 0 || now - ticks[i] > WINDOW || ticks[i] > now) continue;
            hits++;
            total += damage[i];
        }
        return hits >= HITS || maxHealth > 0 && total >= maxHealth * SHARE;
    }

    public boolean quiet(long now) {
        return now - lastHit >= QUIET;
    }

    /** True once per cooldown while hammered: the moment to break contact. */
    public boolean escape(long now, double maxHealth) {
        if (hammered(now, maxHealth)) keepAwayUntil = now + KEEP_AWAY;
        if (now < nextEscape || !hammered(now, maxHealth)) return false;
        nextEscape = now + ESCAPE_COOLDOWN;
        return true;
    }

    /**
     * Whether he should stay out of reach: he broke off a barrage and it has not stopped. Charging back in
     * would only put him in it again.
     */
    public boolean keepingAway(long now) {
        return now < keepAwayUntil && !quiet(now);
    }
}
