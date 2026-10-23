package com.onepunchcrafts.runtime.combat;

/**
 * Garou's fight with one opponent, as monsterization counts it. The fight goes on while blows are traded with
 * that opponent, either way, and it stays near; fighting others meanwhile does not end it. A blow of Garou's
 * advances his monsterization once that opponent has struck him (or had a blow parried) within the last minute.
 */
public final class GarouEncounterRules {
    /** A minute without a blow traded either way ends the fight; so does a threat older than this. */
    public static final long MEMORY_TICKS = 1200;
    /** The opponent stays within a 100-block diameter. */
    public static final double REACH = 50;
    /** A fight's first two seconds earn nothing, so a single passing exchange is not an evolution. */
    public static final long SETTLE_TICKS = 40;
    /** Blows closer together than this count once. */
    public static final long SPACING_TICKS = 12;

    private GarouEncounterRules() {}

    /** Whether the fight with this opponent is over. */
    public static boolean over(long now, long lastExchange, double distance) {
        return now - lastExchange > MEMORY_TICKS || !(distance <= REACH);
    }

    /** Whether a blow of Garou's at this moment advances his monsterization. */
    public static boolean counts(long now, long first, long threat, long lastCounted) {
        return now - first >= SETTLE_TICKS && now - threat <= MEMORY_TICKS && now - lastCounted >= SPACING_TICKS;
    }
}
