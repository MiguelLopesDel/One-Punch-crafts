package com.onepunchcrafts.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every blow of the God Slayer storm has its own pose at its damage tick, the arms alternating. */
class GodSlayerAnimationTest {
    @Test
    void everyBlowAndTheFinishHaveTheirOwnPoseAtTheirDamageTick() throws IOException {
        JsonObject bones = JsonParser.parseString(Files.readString(Path.of(
                        "src/main/resources/assets/onepunchcrafts/player_animation/garou_god_slayer_storm.json")))
                .getAsJsonObject().getAsJsonObject("animations").getAsJsonObject("garou_god_slayer_storm")
                .getAsJsonObject("bones");
        for (int blow = 0; blow < GarouContent.GOD_SLAYER_BLOWS; blow++) {
            int tick = GarouContent.godSlayerBlowTick(blow);
            String arm = blow % 2 == 0 ? "right_arm" : "left_arm";
            float[] strike = key(bones, arm, tick), windUp = key(bones, arm, tick - 1);
            assertNotNull(strike, "blow " + blow + " has a pose at tick " + tick);
            assertNotNull(windUp, "blow " + blow + " has a wind-up");
            assertTrue(distance(strike, windUp) >= 40, "blow " + blow + " swings visibly");
            assertTrue(strike[0] <= -70, "blow " + blow + " reaches out");
        }
        float[] right = key(bones, "right_arm", GarouContent.GOD_SLAYER_FINISHER_AT);
        float[] left = key(bones, "left_arm", GarouContent.GOD_SLAYER_FINISHER_AT);
        assertNotNull(right);
        assertNotNull(left);
        assertTrue(right[0] <= -85 && left[0] <= -85, "both palms drive out at the finish");
    }

    private static float[] key(JsonObject bones, String bone, int tick) {
        JsonObject rotation = bones.getAsJsonObject(bone).getAsJsonObject("rotation");
        for (String key : rotation.keySet())
            if (Math.abs(Double.parseDouble(key) - tick / 20.0) < 1e-6) {
                var v = rotation.getAsJsonObject(key).getAsJsonArray("vector");
                return new float[]{v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat()};
            }
        return null;
    }

    private static double distance(float[] a, float[] b) {
        return Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
    }
}
