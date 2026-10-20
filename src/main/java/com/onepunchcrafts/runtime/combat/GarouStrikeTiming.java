package com.onepunchcrafts.runtime.combat;

/** Contact beats match the active portion of the existing animation, in server ticks. */
public record GarouStrikeTiming(String animation, int contactTick, int durationTicks) {
    public static GarouStrikeTiming of(boolean finisher, MartialString.Finisher kind) {
        if (!finisher) return new GarouStrikeTiming("garou_jab", 1, 7);
        return switch (kind) {
            case CROSS -> new GarouStrikeTiming("garou_cross", 6, 9);
            case SIDE_KICK -> new GarouStrikeTiming("garou_side_kick", 5, 8);
            case UPPERCUT -> new GarouStrikeTiming("garou_uppercut", 4, 9);
        };
    }
}
