package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.api.Id;

import java.util.HashMap;
import java.util.Map;

/**
 * Fatigue from repeating one technique: not a fixed recharge, and not a stamina shared by them all.
 * Each technique has its own meter. A use fills a share of it ({@code 1 / uses}) and it drains on its
 * own, empty again after {@code recoverySeconds}; so a few uses in a row are fine, and a steady pace
 * slower than the drain never tires. When it fills, that technique alone is spent until the meter has
 * drained completely; every other technique stays at hand.
 */
public final class TechniqueFatigue {
    /** Uses in a quick burst before tiring, and seconds for a full meter to drain. */
    public record Profile(int uses, double recoverySeconds) {
        public Profile {
            if (uses < 1 || !(recoverySeconds > 0)) throw new IllegalArgumentException("Invalid fatigue " + uses + "/" + recoverySeconds);
        }
    }

    private static final class Meter {
        double level;
        long at;
        boolean tired;
    }

    private final Map<Id, Meter> meters = new HashMap<>();

    private static double drained(Meter meter, Profile profile, long now) {
        double perTick = 1 / (profile.recoverySeconds() * 20);
        return Math.max(0, meter.level - Math.max(0, now - meter.at) * perTick);
    }

    private Meter update(Id technique, Profile profile, long now) {
        Meter meter = meters.computeIfAbsent(technique, ignored -> new Meter());
        meter.level = drained(meter, profile, now);
        meter.at = now;
        if (meter.tired && meter.level <= 0) meter.tired = false;
        return meter;
    }

    /** Whether the technique can be used now. */
    public boolean ready(Id technique, Profile profile, long now) {
        return !update(technique, profile, now).tired;
    }

    /** Records a use; returns true when this use is the one that tires the technique. */
    public boolean use(Id technique, Profile profile, long now) {
        Meter meter = update(technique, profile, now);
        meter.level += 1.0 / profile.uses();
        if (meter.level >= 1 - 1e-9 && !meter.tired) {
            meter.level = 1;
            meter.tired = true;
            return true;
        }
        return false;
    }

    /** Seconds until a tired technique is back (0 when it is not tired). */
    public double secondsLeft(Id technique, Profile profile, long now) {
        Meter meter = update(technique, profile, now);
        return meter.tired ? meter.level * profile.recoverySeconds() : 0;
    }

    /** The meter's fill, 0..1, for display. */
    public double level(Id technique, Profile profile, long now) {
        return update(technique, profile, now).level;
    }
}
