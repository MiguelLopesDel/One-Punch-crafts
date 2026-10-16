package com.onepunchcrafts.common.nuclear;

/**
 * How a nuclear blast unfolds, in seconds since the detonation and blocks: the sizes and intensities
 * the shaders draw and the moments the client reacts to. Kept apart from rendering so it can be
 * tested. `scale` is the blast's size (the crater radius); every length scales with it.
 *
 * <ul>
 *   <li>0 to 0.15 s: the flash, a white-out that lights the whole world.</li>
 *   <li>0.15 to 1.5 s: the fireball swells and cools from white-yellow through orange to dark red.</li>
 *   <li>0.2 to 2 s: the shock wave runs out over the ground, with a condensation shell and a dust ring.</li>
 *   <li>2 to 12 s: the fireball rises on a stem of dust and opens into the mushroom cap, which then
 *       hangs in the sky and thins out until {@link #LIFETIME}.</li>
 * </ul>
 * The sound and the shaking only reach the viewer with the shock front: first silence, then violence.
 */
public final class NuclearBlastTimeline {
    /** Seconds the cloud stays in the sky. */
    public static final float LIFETIME = 60;
    /** Past this distance the flash no longer floods the view: it is a light on the horizon. */
    public static final float FLASH_RANGE = 300;
    /** Speed of sound, in blocks per second (17 blocks a tick). */
    public static final float SOUND_SPEED = 340;
    /** The shock's own radius, as a multiple of the scale; past it, it travels at the speed of sound. */
    static final float SHOCK_REACH = 2.0f;
    static final float SHOCK_TIME = 0.6f;

    private NuclearBlastTimeline() {}

    /** The flash, 1 at the detonation and gone by 0.3 s; it fades out towards {@link #FLASH_RANGE}. */
    public static float flash(float age, double distance, int scale) {
        return flashTime(age) * flashReach(distance);
    }

    /**
     * The flash's strength over time, for a viewer it reaches whole. A real one comes twice: a very
     * short first pulse, a dip as the shock front hides the fireball, then a longer, weaker second
     * pulse that keeps the land lit for a few seconds.
     */
    public static float flashTime(float age) {
        if (age < 0 || age > 4f) return 0;
        float first = (float) Math.exp(-age / 0.04);
        float second = 0.3f * smoothstep(0.12f, 0.45f, age) * (float) Math.exp(-Math.max(0, age - 0.45f) / 1.1f);
        return first + second;
    }

    /** How much of the flash reaches a viewer `distance` blocks away. */
    public static float flashReach(double distance) {
        if (distance >= FLASH_RANGE) return 0;
        return 1 - smoothstep(FLASH_RANGE * 0.4f, FLASH_RANGE, (float) distance);
    }

    /** The fireball's heat: white-hot until 0.15 s, deep orange by 1.5 s, then a long dying glow. */
    public static float heat(float age) {
        if (age < 0) return 0;
        if (age < 0.15f) return 1;
        return (float) Math.exp(-(age - 0.15f) / 1.3f);
    }

    /** The height of the fireball (later the cap) above ground zero. */
    public static float capHeight(float age, int scale) {
        if (age <= 0) return 0;
        // slow and steady: a cloud this size that shot up quickly would read as small
        return (float) (scale * (0.35 * (1 - Math.exp(-age / 0.3)) + 2.6 * (1 - Math.exp(-Math.max(0, age - 0.6) / 11.0))));
    }

    /** The radius of the fireball, which grows into the cap. */
    public static float capRadius(float age, int scale) {
        if (age <= 0) return 0;
        return (float) (scale * (0.45 * (1 - Math.exp(-age / 0.18)) + 1.25 * (1 - Math.exp(-Math.max(0, age - 1.2) / 9.0))));
    }

    /** How far the fireball has flattened into a cap: 0 a ball, 1 the mushroom's cap. */
    public static float flatten(float age) {
        return smoothstep(1.5f, 9f, age);
    }

    /** How much of the stem of dust has been drawn up under the cap. */
    public static float stem(float age) {
        return smoothstep(1.0f, 3.0f, age);
    }

    /** The cloud's opacity: whole until 35 s, then it thins away. */
    public static float opacity(float age) {
        return 1 - smoothstep(35, LIFETIME, age);
    }

    /** The cloud's visible activity, fading with opacity and time. */
    public static float activity(float age) {
        if (age < 0 || age >= LIFETIME) return 0;
        return opacity(age) * (float) Math.exp(-Math.max(age, 0) / 30);
    }

    /** The visible dust updraft under the cap. */
    public static float updraft(float age) {
        return stem(age) * activity(age);
    }

    /** The visible cap circulation. */
    public static float circulation(float age) {
        return flatten(age) * activity(age);
    }

    /** The radius of the shock front while it is still visible. */
    public static float shockRadius(float age, int scale) {
        if (age <= 0) return 0;
        return (float) (scale * SHOCK_REACH * (1 - Math.exp(-age / SHOCK_TIME)));
    }

    /** The condensation shell's opacity, briefly visible as the front leaves. */
    public static float condensation(float age) {
        return 0.5f * smoothstep(0.15f, 0.3f, age) * (1 - smoothstep(0.6f, 1.4f, age));
    }

    /** The strength of the shock's heat-haze distortion. */
    public static float distortion(float age) {
        return smoothstep(0.15f, 0.25f, age) * (1 - smoothstep(1.4f, 2.2f, age));
    }

    /** The radius of the ground surge (the dust ring) and its strength. */
    public static float surgeRadius(float age, int scale) {
        if (age <= 0) return 0;
        return (float) (scale * 1.3 * (1 - Math.exp(-age / 1.2)));
    }

    public static float surge(float age) {
        return smoothstep(0.3f, 1.0f, age) * (1 - smoothstep(10, 25, age));
    }

    /** Seconds until the shock front, and with it the sound, reaches a viewer `distance` blocks away. */
    public static float arrival(double distance, int scale) {
        double reach = scale * SHOCK_REACH * 0.95;
        if (distance <= reach) return (float) (-SHOCK_TIME * Math.log(1 - distance / (scale * SHOCK_REACH)));
        double edge = -SHOCK_TIME * Math.log(0.05);
        return (float) (edge + (distance - reach) / SOUND_SPEED);
    }

    /** How hard the camera shakes as the front passes, from 1 at ground zero down to nothing far away. */
    public static float shake(double distance, int scale) {
        double far = distance / (scale * 4.0);
        return (float) (1 / (1 + far * far));
    }

    /** The white-out of a player the flash blinded for `blindTicks`: whole at first, then clearing. */
    public static float whiteout(float ageTicks, int blindTicks) {
        if (blindTicks <= 0 || ageTicks < 0) return 0;
        return 1 - smoothstep(blindTicks * 0.35f, blindTicks, ageTicks);
    }

    static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }
}
