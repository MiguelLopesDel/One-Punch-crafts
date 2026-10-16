package com.onepunchcrafts.client.render;

import java.util.ArrayList;
import java.util.List;

/** Minecraft-model units; shared by the actual body layer and the standalone geometry preview. */
public final class MonsterGarouGeometry {
    public enum Bone { BODY, HEAD, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG, LEFT_WING, RIGHT_WING, EXTRA_LEFT, EXTRA_RIGHT }
    public record Box(Bone bone, float x, float y, float z, float w, float h, float d, boolean vein) {}
    private MonsterGarouGeometry() {}
    public static List<Box> boxes(int stage) {
        List<Box> boxes = new ArrayList<>();
        if (stage <= 0) return boxes;
        for (Bone arm : new Bone[]{Bone.LEFT_ARM, Bone.RIGHT_ARM}) {
            float x = arm == Bone.LEFT_ARM ? -1 : -3;
            boxes.add(new Box(arm, x - 0.15f, 3, -2.15f, 4.3f, 7.15f, 4.3f, false));
            boxes.add(new Box(arm, x + 1.5f, 3, -2.24f, 0.45f, 6, 0.12f, true));
        }
        if (stage < 2) return List.copyOf(boxes);
        boxes.add(new Box(Bone.BODY, -4.2f, -0.1f, -2.2f, 8.4f, 12.2f, 4.4f, false));
        boxes.add(new Box(Bone.BODY, -0.22f, 5, -2.3f, 0.44f, 5.5f, 0.15f, true));
        for (int sign : new int[]{-1, 1}) {
            for (int step = 0; step < 3; step++)
                boxes.add(new Box(Bone.BODY, sign < 0 ? -3.7f + step : 2.5f - step,
                        1.5f + step * 1.3f, -2.3f, 1.2f, 0.45f, 0.15f, true));
            boxes.add(new Box(Bone.HEAD, sign < 0 ? -4.3f : 2.8f, -11, -1.8f, 1.5f, 6.5f, 3.4f, false));
        }
        for (int sign : new int[]{-1, 1})
            boxes.add(new Box(Bone.HEAD, sign < 0 ? -4.15f : 3.25f, -12.5f, -1.5f, 0.9f, 2, 2.7f, false));
        // A brow and side plates leave the player's face readable instead of replacing their skin.
        boxes.add(new Box(Bone.HEAD, -4.15f, -8.15f, -4.15f, 8.3f, 1.8f, 8.3f, false));
        boxes.add(new Box(Bone.HEAD, -3.5f, -6.35f, -4.22f, 2.1f, 0.35f, 0.12f, true));
        boxes.add(new Box(Bone.HEAD, 1.4f, -6.35f, -4.22f, 2.1f, 0.35f, 0.12f, true));
        for (Bone leg : new Bone[]{Bone.LEFT_LEG, Bone.RIGHT_LEG})
            boxes.add(new Box(leg, -2.1f, 0, -2.1f, 4.2f, 12.1f, 4.2f, false));
        if (stage < 3) return List.copyOf(boxes);
        for (Bone wing : new Bone[]{Bone.LEFT_WING, Bone.RIGHT_WING}) {
            boolean left = wing == Bone.LEFT_WING;
            boxes.add(new Box(wing, left ? 0 : -13, -3, 0, 13, 1.5f, 1.1f, false));
            boxes.add(new Box(wing, left ? 12 : -14, -6, 0, 2, 4.5f, 1.1f, false));
            boxes.add(new Box(wing, left ? 1 : -12, -1.5f, 0.1f, 11, 6, 0.5f, false));
            boxes.add(new Box(wing, left ? 1 : -9, 4.5f, 0.1f, 8, 3.5f, 0.5f, false));
            boxes.add(new Box(wing, left ? 1 : -6, 8, 0.1f, 5, 3, 0.5f, false));
            boxes.add(new Box(wing, left ? 0.5f : -12, -2.7f, -0.05f, 11.5f, 0.45f, 0.15f, true));
        }
        if (stage < 4) return List.copyOf(boxes);
        for (Bone arm : new Bone[]{Bone.EXTRA_LEFT, Bone.EXTRA_RIGHT}) {
            boxes.add(new Box(arm, -1.75f, -1.5f, -1.75f, 3.5f, 7, 3.5f, false));
            boxes.add(new Box(arm, -1.65f, 5.5f, -1.65f, 3.3f, 5, 3.3f, false));
            boxes.add(new Box(arm, -1.8f, 10.5f, -2, 3.6f, 2.5f, 4, false));
            boxes.add(new Box(arm, -0.22f, 0, -1.85f, 0.44f, 5, 0.15f, true));
            boxes.add(new Box(arm, -0.22f, 6, -1.75f, 0.44f, 4.2f, 0.15f, true));
        }
        return List.copyOf(boxes);
    }
    /** Exact extension curve used by the rendered arms at the server's two impact ticks. */
    public static float punch(float age, int hand) {
        float t = age - (hand == 0 ? 2 : 5);
        return Math.max(0, 1 - Math.abs(t) / 1.25f);
    }
}
