package com.onepunchcrafts.client.model;

import com.onepunchcrafts.client.model.BorosNpcGeometry.Point;
import com.onepunchcrafts.runtime.combat.BorosNpcPose.Bone;
import com.onepunchcrafts.runtime.combat.BorosRegeneration;

/**
 * Boros torn apart and re-formed from his eye, as after the Consecutive Normal Punches. Over the rebuild:
 * - burst (0 to BURST): every piece of the body flies outward, tumbling and shrinking away;
 * - eye (BURST to REFORM): only the eye is left, on a lump of flesh, floating where the head was;
 * - reform (REFORM to SETTLED): the pieces grow out of the eye back into place, head first, legs last;
 * - settle (SETTLED to END): whole again, the action's pose fully back.
 * Positions are in model pixels (Minecraft model space, y down). Shared by the model and the preview.
 */
public final class BorosNpcTear {
    private BorosNpcTear() {}

    public static final float BURST = 3, REFORM = 7, SETTLED = 17, END = BorosRegeneration.REBUILD_TICKS;
    /** Ticks each piece takes to grow back. */
    private static final float GROW = 4;
    /** How far the pieces fly, in model pixels (about two blocks at render scale). */
    private static final float FLIGHT = 26;
    /** The eye he re-forms from, in model space. */
    public static final Point EYE = new Point(0, -3.7f, -4.3f);
    private static final Point CORE = new Point(0, 6, 0);
    /** Pieces this close to the eye are the flesh it clings to: they shrink onto it instead of flying. */
    private static final float CORE_RADIUS = 7;
    private static final float CORE_SCALE = .35f;
    /** The lump sits behind the eye, so the eye stays in front of it. */
    private static final Point CORE_ANCHOR = new Point(0, -3.7f, -1.2f);
    /** Farthest piece from the eye (the feet), which grows back last. */
    private static final float REACH = 30;

    /** Offset and scale of one piece; the spins tumble it around its own center. */
    public record Transform(float dx, float dy, float dz, float scale, float spinX, float spinZ) {
        public static final Transform IDENTITY = new Transform(0, 0, 0, 1, 0, 0);
        public boolean visible() { return scale > .001f; }
    }

    public static boolean active(float age) { return age >= 0 && age < END; }

    /** Where a piece rests in model space: its bone's pivot (and the parent's, for shins and forearms) plus its local center. */
    public static Point rest(Bone bone, Point local) {
        Point pivot = BorosNpcGeometry.pivot(bone);
        float x = pivot.x() + local.x(), y = pivot.y() + local.y(), z = pivot.z() + local.z();
        Bone parent = switch (bone) {
            case RIGHT_SHIN -> Bone.RIGHT_LEG; case LEFT_SHIN -> Bone.LEFT_LEG;
            case RIGHT_FOREARM -> Bone.RIGHT_ARM; case LEFT_FOREARM -> Bone.LEFT_ARM;
            default -> null;
        };
        if (parent != null) {
            Point hip = BorosNpcGeometry.pivot(parent);
            x += hip.x(); y += hip.y(); z += hip.z();
        }
        return new Point(x, y, z);
    }

    public static Point center(BorosNpcGeometry.Box box) {
        return rest(box.bone(), new Point(box.x() + box.w() / 2, box.y() + box.h() / 2, box.z() + box.d() / 2));
    }

    public static Point center(BorosNpcGeometry.Spike spike) {
        Point a = spike.base(), b = spike.tip();
        return rest(spike.bone(), new Point((a.x() + b.x()) / 2, (a.y() + b.y()) / 2, (a.z() + b.z()) / 2));
    }

    /** A piece resting at `center`; `index` gives each piece its own flight. */
    public static Transform at(float age, Point center, int index) {
        if (!active(age)) return Transform.IDENTITY;
        float seed = hash(index), seed2 = hash(index * 31 + 7);
        if (distance(center) < CORE_RADIUS) {
            // The eye keeps a lump of flesh, so it reads as an eyeball from any side.
            float scale;
            if (age < BURST) { float k = age / BURST; scale = 1 - (1 - CORE_SCALE) * (1 - (1 - k) * (1 - k)); }
            else if (age < REFORM) scale = CORE_SCALE;
            else { float g = Math.min(1, (age - REFORM) / GROW); scale = CORE_SCALE + (1 - CORE_SCALE) * g * g * (3 - 2 * g); }
            float pull = 1 - scale;
            return new Transform((CORE_ANCHOR.x() - center.x()) * pull, (CORE_ANCHOR.y() - center.y()) * pull,
                    (CORE_ANCHOR.z() - center.z()) * pull, scale, 0, 0);
        }
        if (age < BURST) {
            float k = age / BURST, out = 1 - (1 - k) * (1 - k);
            float dx = center.x() - CORE.x() + (seed - .5f) * 6, dy = center.y() - CORE.y() + (seed2 - .5f) * 6;
            float dz = center.z() - CORE.z() + (seed * seed2 - .25f) * 10;
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (length < .01f) { dx = 0; dy = -1; dz = 0; length = 1; }
            float distance = FLIGHT * (.7f + .6f * seed) * out;
            // Out and slightly up, then falling (model y points down).
            float fall = -8 * out + 10 * k * k;
            return new Transform(dx / length * distance, dy / length * distance + fall, dz / length * distance,
                    (1 - k * k), (seed - .5f) * 720 * k, (seed2 - .5f) * 720 * k);
        }
        // Head first, then torso, arms and legs: whole by SETTLED.
        float start = REFORM + order(center) * (SETTLED - REFORM - GROW);
        if (age < start) return new Transform(0, 0, 0, 0, 0, 0);
        float g = Math.min(1, (age - start) / GROW);
        g = g * g * (3 - 2 * g);
        float back = 1 - g;
        return new Transform((EYE.x() - center.x()) * back, (EYE.y() - center.y()) * back, (EYE.z() - center.z()) * back,
                g, 0, 0);
    }

    /**
     * How much of the action's pose shows: none while he is in pieces (pieces and eye stay where the body
     * rested), coming back as he re-forms.
     */
    public static float poseWeight(float age) {
        if (!active(age)) return 1;
        if (age < REFORM) return 0;
        float g = Math.min(1, (age - REFORM) / (SETTLED - REFORM));
        return g * g * (3 - 2 * g);
    }

    /** The eye swells while the body is gone, then settles back into its socket as the head grows around it. */
    public static float eyeScale(float age) {
        if (!active(age)) return 1;
        float in = Math.min(1, age / BURST), out = age < REFORM ? 1 : Math.max(0, 1 - (age - REFORM) / GROW);
        return 1 + .6f * in * out;
    }

    /** 0 for the pieces nearest the eye, 1 for the farthest. */
    private static float order(Point center) {
        return Math.min(1, distance(center) / REACH);
    }

    private static float distance(Point center) {
        float dx = center.x() - EYE.x(), dy = center.y() - EYE.y(), dz = center.z() - EYE.z();
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float hash(int n) {
        int h = n * 0x9E3779B1;
        h ^= h >>> 15; h *= 0x85EBCA77; h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }
}
