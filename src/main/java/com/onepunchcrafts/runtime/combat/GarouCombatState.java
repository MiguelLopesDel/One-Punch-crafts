package com.onepunchcrafts.runtime.combat;

/** Bounded, dependency-free timers and held-input state for Garou combat. */
public final class GarouCombatState {
    public static final long DASH_DURATION_TICKS = 6;
    public static final long HOVER_DURATION_TICKS = 12;
    public static final long PERFECT_PARRY_TICKS = 3;

    private boolean dashStarted;
    private long dashStartedAt;
    private long dashUntil;
    private Direction dashDirection = Direction.ZERO;

    private boolean guardHeld;
    private long guardStartedAt;
    private boolean parryWindowStarted;
    private long parryStartedAt;

    private boolean hoverRequested;
    private long hoverStartedAt;
    private long hoverUntil;

    /** Starts a dash if one is not currently active. Cosmic state adds no resource cost. */
    public boolean startDash(long now, float forward, float strafe, float vertical, boolean cosmic) {
        if (dashing(now)) return false;
        dashDirection = Direction.normalized(forward, strafe, vertical);
        dashStarted = true;
        dashStartedAt = now;
        dashUntil = saturatedAdd(now, DASH_DURATION_TICKS);
        guardHeld = false;
        parryWindowStarted = false;
        return true;
    }

    public void stopDash() {
        dashStarted=false;
        dashUntil=0;
        dashDirection=Direction.ZERO;
    }

    public boolean dashing(long now) {
        return dashStarted && now >= dashStartedAt && now < dashUntil;
    }

    public long dashUntil() {
        return dashUntil;
    }

    public Direction dashDirection() {
        return dashDirection;
    }

    /** Updates guard state; only a rising edge opens a new perfect-parry window. */
    public void setGuard(boolean held, long now) {
        if (held && !guardHeld) {
            guardStartedAt = now;
            parryStartedAt = now;
            parryWindowStarted = true;
        }
        guardHeld = held;
    }

    public boolean guardHeld() {
        return guardHeld;
    }

    public long guardStartedAt() {
        return guardStartedAt;
    }

    public boolean canParry(long now) {
        return canParry(now, 0);
    }

    /** Pattern recognition extends a fresh guard press without reopening a consumed parry. */
    public boolean canParry(long now, int extraTicks) {
        return guardHeld && parryWindowStarted && now >= parryStartedAt
                && now < saturatedAdd(parryStartedAt, PERFECT_PARRY_TICKS + extraTicks);
    }

    /** A successful parry consumes this press's perfect window. */
    public void consumeParry() { parryWindowStarted = false; }

    public long parryStartedAt() {
        return parryStartedAt;
    }

    /** Begins the one hover allowance for a fresh jump hold. */
    public boolean beginHover(long now) {
        if (hoverRequested) return false;
        hoverRequested = true;
        hoverStartedAt = now;
        hoverUntil = saturatedAdd(now, HOVER_DURATION_TICKS);
        return true;
    }

    public boolean hovering(long now) {
        return hoverRequested && now >= hoverStartedAt && now < hoverUntil;
    }

    public long hoverUntil() {
        return hoverUntil;
    }

    /** Releasing jump permits a later fresh hold to start another hover. */
    public void releaseHover() {
        hoverRequested = false;
    }

    /** Clears all transient combat input and timers. */
    public void clear() {
        dashStarted = false;
        dashStartedAt = 0;
        dashUntil = 0;
        dashDirection = Direction.ZERO;
        guardHeld = false;
        guardStartedAt = 0;
        parryWindowStarted = false;
        parryStartedAt = 0;
        hoverRequested = false;
        hoverStartedAt = 0;
        hoverUntil = 0;
    }

    private static long saturatedAdd(long value, long amount) {
        if (value > Long.MAX_VALUE - amount) return Long.MAX_VALUE;
        return value + amount;
    }

    public record Direction(float forward, float strafe, float vertical) {
        private static final Direction ZERO = new Direction(0.0f, 0.0f, 0.0f);

        private static Direction normalized(float forward, float strafe, float vertical) {
            double x = finiteOrZero(forward);
            double y = finiteOrZero(strafe);
            double z = finiteOrZero(vertical);
            double length = Math.sqrt(x * x + y * y + z * z);
            if (!(length > 0.0) || !Double.isFinite(length)) return ZERO;
            return new Direction((float) (x / length), (float) (y / length), (float) (z / length));
        }

        private static double finiteOrZero(float value) {
            return Float.isFinite(value) ? value : 0.0;
        }
    }
}
