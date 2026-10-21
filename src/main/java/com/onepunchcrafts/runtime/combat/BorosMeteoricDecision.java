package com.onepunchcrafts.runtime.combat;

/**
 * When Boros resorts to Meteoric Burst, his trump card: it burns his energy, which is his life. Life here is his
 * body plus what his energy can regrow (BorosRegeneration.reserve).
 * - Against Saitama: once his life is down to LIFE_THRESHOLD.
 * - Against anyone else: below LIFE_THRESHOLD and losing. Losing means that, at the rates of the last
 *   WINDOW_SECONDS, his opponent would outlast him.
 */
public final class BorosMeteoricDecision {
    /** Life (body plus energy reserve) at or below which he considers his trump card. */
    public static final double LIFE_THRESHOLD = 500_000_000;
    /** How far back he measures the damage he deals and takes, in seconds. */
    public static final int WINDOW_SECONDS = 20;
    /** He judges the fight only once he has measured this much of it, in seconds. */
    public static final int MIN_SECONDS = 10;

    private final double[] dealt = new double[WINDOW_SECONDS], taken = new double[WINDOW_SECONDS];
    private final long[] second = new long[WINDOW_SECONDS];
    private long firstSecond = Long.MIN_VALUE;

    public void dealt(long tick, double amount) { add(dealt, tick, amount); }

    public void taken(long tick, double amount) { add(taken, tick, amount); }

    private void add(double[] into, long tick, double amount) {
        if (!(amount > 0) || !Double.isFinite(amount)) return;
        long now = tick / 20;
        if (firstSecond == Long.MIN_VALUE) firstSecond = now;
        int slot = (int) Math.floorMod(now, (long) WINDOW_SECONDS);
        if (second[slot] != now) { second[slot] = now; dealt[slot] = 0; taken[slot] = 0; }
        into[slot] += amount;
    }

    /** A new opponent: the old measurements say nothing about this fight. */
    public void reset() {
        java.util.Arrays.fill(dealt, 0);
        java.util.Arrays.fill(taken, 0);
        java.util.Arrays.fill(second, 0);
        firstSecond = Long.MIN_VALUE;
    }

    private double sum(double[] values, long tick) {
        long now = tick / 20;
        double total = 0;
        for (int i = 0; i < WINDOW_SECONDS; i++) if (now - second[i] < WINDOW_SECONDS && second[i] <= now) total += values[i];
        return total;
    }

    /**
     * Whether, at the current rates, the opponent outlasts him: the time he needs to bring it down exceeds the
     * time it needs to bring him down. Nothing measured yet, or nothing taken, is not losing.
     */
    public boolean losing(long tick, double life, double opponentHealth) {
        if (firstSecond == Long.MIN_VALUE || tick / 20 - firstSecond < MIN_SECONDS) return false;
        double seconds = Math.min(WINDOW_SECONDS, tick / 20 - firstSecond + 1);
        double dealtRate = sum(dealt, tick) / seconds, takenRate = sum(taken, tick) / seconds;
        if (!(takenRate > 0)) return false;
        double toWin = dealtRate > 0 ? opponentHealth / dealtRate : Double.POSITIVE_INFINITY;
        double toLose = life / takenRate;
        return toWin > toLose;
    }

    public boolean wants(long tick, boolean againstSaitama, double life, double opponentHealth) {
        if (life > LIFE_THRESHOLD) return false;
        return againstSaitama || losing(tick, life, opponentHealth);
    }
}
