package com.onepunchcrafts.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Cross Fang must read as six separate blows and a finisher: each blow has its own pose at the
 * very tick its damage lands, with a visible swing, the arms alternate (water left, wind right), and
 * the fangs extend both arms at once. Guards the animation against drifting from the timeline.
 */
class CrossFangAnimationTest {
    private static final Path ANIMATIONS = Path.of("src/main/resources/assets/onepunchcrafts/player_animation");

    @Test
    void everyBlowAndTheFangsHaveTheirOwnPoseAtTheirDamageTick() throws IOException {
        JsonObject bones = JsonParser.parseString(Files.readString(ANIMATIONS.resolve("garou_cross_fang_assault.json")))
                .getAsJsonObject().getAsJsonObject("animations").getAsJsonObject("garou_cross_fang_assault")
                .getAsJsonObject("bones");
        for (int hit = 0; hit < GarouContent.CROSS_FANG_ASSAULT_HITS; hit++) {
            int tick = GarouContent.crossFangHitTick(hit) - GarouContent.CROSS_FANG_FLOW_TICKS;
            String arm = hit % 2 == 0 ? "left_arm" : "right_arm";
            float[] strike = key(bones, arm, tick);
            float[] windUp = key(bones, arm, tick - 1);
            assertNotNull(strike, "blow " + hit + " has a pose at its damage tick " + tick);
            assertNotNull(windUp, "blow " + hit + " has a wind-up the tick before");
            assertTrue(distance(strike, windUp) >= 40, "blow " + hit + " swings visibly: " + distance(strike, windUp) + "°");
            assertTrue(strike[0] <= -70, "blow " + hit + " reaches forward");
        }
        int fangs = GarouContent.CROSS_FANG_FINISHER_AT - GarouContent.CROSS_FANG_FLOW_TICKS;
        float[] right = key(bones, "right_arm", fangs), left = key(bones, "left_arm", fangs);
        assertNotNull(right);
        assertNotNull(left);
        assertTrue(right[0] <= -95 && left[0] <= -95, "both arms thrust at the fangs");
        assertTrue(Math.signum(right[1]) != Math.signum(left[1]), "the arms cross (opposite yaw)");
    }

    @Test
    void theFlowAnimationFitsTheStance() throws IOException {
        JsonObject flow = JsonParser.parseString(Files.readString(ANIMATIONS.resolve("garou_cross_fang_flow.json")))
                .getAsJsonObject().getAsJsonObject("animations").getAsJsonObject("garou_cross_fang_flow");
        assertTrue(Math.abs(flow.get("animation_length").getAsDouble() - GarouContent.CROSS_FANG_FLOW_TICKS / 20.0) < 1e-6);
    }

    private static float[] key(JsonObject bones, String bone, int tick) {
        JsonObject rotation = bones.getAsJsonObject(bone).getAsJsonObject("rotation");
        for (String key : rotation.keySet()) {
            if (Math.abs(Double.parseDouble(key) - tick / 20.0) < 1e-6) {
                var vector = rotation.getAsJsonObject(key).getAsJsonArray("vector");
                return new float[]{vector.get(0).getAsFloat(), vector.get(1).getAsFloat(), vector.get(2).getAsFloat()};
            }
        }
        return null;
    }

    private static double distance(float[] a, float[] b) {
        return Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
    }
}
