package com.onepunchcrafts.runtime.combat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Short-lived, opponent-specific pattern recognition; never grants damage immunity. */
public final class GarouAdaptationState {
    private record Pattern(UUID attacker, String move) {}
    private static final class Reading {
        int repetitions;
        long last;
    }
    private final Map<Pattern, Reading> readings = new LinkedHashMap<>();
    private UUID counterTarget;
    private long counterUntil;

    /** Multi-hit bursts count at most once every eight ticks, not as instant mastery. */
    public boolean observe(UUID attacker, String move, long now) {
        readings.values().removeIf(reading -> now - reading.last > 600);
        Pattern key = new Pattern(attacker, move);
        Reading reading = readings.get(key);
        if (reading == null) {
            if (readings.size() >= 16) readings.remove(readings.keySet().iterator().next());
            reading = new Reading();
            reading.last = now;
            reading.repetitions = 1;
            readings.put(key, reading);
        } else if (now - reading.last >= 8) {
            reading.last = now;
            reading.repetitions = Math.min(3, reading.repetitions + 1);
        }
        return reading.repetitions >= 3;
    }

    /** Query without counting another observation or reviving expired knowledge. */
    public int progress(UUID attacker, String move, long now) {
        Reading reading = readings.get(new Pattern(attacker, move));
        return reading == null || now - reading.last > 600 ? 0 : reading.repetitions;
    }

    public boolean counterReady(UUID target, long now) {
        return target != null && target.equals(counterTarget) && now <= counterUntil;
    }

    public void openCounter(UUID attacker, long now) {
        counterTarget = attacker;
        counterUntil = now + 12;
    }

    public boolean consumeCounter(UUID target, long now) {
        if (!counterReady(target, now)) return false;
        counterTarget = null;
        return true;
    }
}
