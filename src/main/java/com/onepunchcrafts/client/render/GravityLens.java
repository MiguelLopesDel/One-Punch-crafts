package com.onepunchcrafts.client.render;

/**
 * The Gravity Knuckle's look over time and its size on screen, shared by the game renderer and the
 * offline preview (tools/gravity-preview reads these through DumpGravityLens, no copy of its own).
 */
public final class GravityLens {
    private GravityLens() {}

    /** The field around the fist while charging, in blocks: how far it bends the picture, and its core. */
    public static final float CHARGE_FIELD = 1.5f, CHARGE_CORE = 0.22f;
    /** Seen from one's own eyes the fist is an arm's length away: smaller, so it does not blind the view. */
    public static final float CHARGE_FIRST_PERSON_FIELD = 0.32f, CHARGE_FIRST_PERSON_CORE = 0.045f;
    /** The singularity left by the punch. Smaller than the pull (14 blocks): the eye reads the core. */
    public static final float WELL_FIELD = 7.0f, WELL_CORE = 1.3f;
    /** Ticks the collapse flash lasts. */
    public static final int FLASH_TICKS = 12;

    /** Strength 0..1 at `age` ticks of a field living `life` ticks: grows in fast, holds, and is squeezed out at the end. */
    public static float strength(float age, float life) {
        if (age < 0 || age > life) return 0;
        float in = Math.min(1, age / 3f);
        float out = Math.min(1, (life - age) / 4f);
        return in * out;
    }

    /** The collapse burst `age` ticks after the collapse. */
    public static float flash(float age) {
        if (age < 0 || age > FLASH_TICKS) return 0;
        return (float) Math.exp(-age / 2.5) * (1 - age / FLASH_TICKS);
    }

    /**
     * A radius in blocks seen from `distance` blocks, in units of the screen's height, through a
     * projection whose vertical focal term is `focalY` (the projection matrix's m11).
     */
    public static float screenRadius(float blocks, float distance, float focalY) {
        return blocks * focalY / Math.max(distance, 0.05f) * 0.5f;
    }
}
