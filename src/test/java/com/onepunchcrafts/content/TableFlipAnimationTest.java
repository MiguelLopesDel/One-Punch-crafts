package com.onepunchcrafts.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.onepunchcrafts.runtime.combat.SeriousTableFlip;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Serious Table Flip must read as a held grip and then one heave: the hands are down at the ground
 * from the grip for as long as Z is held, the heave starts from that same grip on the tick the ground
 * leaves, and both arms are driven forward and up a few ticks later. Guards the animations against
 * drifting from SeriousTableFlip's schedule.
 */
class TableFlipAnimationTest {
    private static final Path ANIMATIONS = Path.of("src/main/resources/assets/onepunchcrafts/player_animation");

    @Test
    void theGripHoldsAsLongAsTheServerAllowsAHold() throws IOException {
        JsonObject grip = animation("saitama_table_flip_grip");
        int longest = SeriousTableFlip.GRIP_TICKS + SeriousTableFlip.LAYER_TICKS * SeriousTableFlip.MAX_DEPTH / SeriousTableFlip.BAND + 100;
        assertTrue(grip.get("animation_length").getAsDouble() * 20 >= longest, "the grip outlasts the longest hold");
        JsonObject bones = grip.getAsJsonObject("bones");
        for (String arm : new String[]{"right_arm", "left_arm"}) {
            float[] gripped = key(bones, arm, SeriousTableFlip.GRIP_TICKS);
            assertNotNull(gripped, arm + " grips by the end of the crouch");
            assertTrue(gripped[0] > -45, arm + " is down at the ground: " + gripped[0]);
        }
    }

    @Test
    void theHeaveStartsFromTheGripAndShovesForwardAndUp() throws IOException {
        JsonObject heave = animation("saitama_table_flip");
        assertEquals(SeriousTableFlip.HEAVE_TICKS / 20.0, heave.get("animation_length").getAsDouble(), 1e-6);
        JsonObject bones = heave.getAsJsonObject("bones");
        JsonObject gripBones = animation("saitama_table_flip_grip").getAsJsonObject("bones");
        for (String arm : new String[]{"right_arm", "left_arm"}) {
            float[] start = key(bones, arm, 0), gripped = key(gripBones, arm, SeriousTableFlip.GRIP_TICKS);
            float[] shove = key(bones, arm, 4);
            assertNotNull(start, arm + " has a pose as the ground leaves");
            assertNotNull(shove, arm + " has its shove pose");
            assertEquals(gripped[0], start[0], 1e-3, arm + " heaves from the grip, no jump between the two");
            assertTrue(shove[0] < -130, arm + " shoves forward and up: " + shove[0]);
        }
    }

    private static JsonObject animation(String name) throws IOException {
        return JsonParser.parseString(Files.readString(ANIMATIONS.resolve(name + ".json"))).getAsJsonObject()
                .getAsJsonObject("animations").getAsJsonObject(name);
    }

    private static float[] key(JsonObject bones, String bone, int tick) {
        JsonObject rotation = bones.getAsJsonObject(bone).getAsJsonObject("rotation");
        for (String key : rotation.keySet())
            if (Math.abs(Double.parseDouble(key) - tick / 20.0) < 1e-6) {
                var vector = rotation.getAsJsonObject(key).getAsJsonArray("vector");
                return new float[]{vector.get(0).getAsFloat(), vector.get(1).getAsFloat(), vector.get(2).getAsFloat()};
            }
        return null;
    }
}
