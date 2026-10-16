package com.onepunchcrafts.client.render;

import com.onepunchcrafts.common.nuclear.NuclearBlast;
import com.onepunchcrafts.common.nuclear.NuclearBlastTimeline;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Writes the nuclear blast as the game computes it (NuclearBlastTimeline and NuclearBlast) for the
 * browser preview (tools/nuclear-preview), which plays these values through the game's own shaders
 * instead of keeping a copy of the timeline that could drift.
 *
 * <p>Run by {@code ./gradlew dumpNuclearTimeline}: {@code <out.json> [crater radius]}.
 */
public final class NuclearBlastTimelineDump {
    static final float AGE_STEP = 0.02f;
    static final int DISTANCE_STEP = 10;
    static final int MAX_DISTANCE = 4000;

    private NuclearBlastTimelineDump() {}

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args[0]);
        int crater = args.length > 1 ? Integer.parseInt(args[1]) : 200;
        int scale = NuclearBlast.visualScale(crater);
        StringBuilder json = new StringBuilder();
        json.append("{\"crater\":").append(crater).append(",\"scale\":").append(scale)
                .append(",\"lifetime\":").append(num(NuclearBlastTimeline.LIFETIME))
                .append(",\"ageStep\":").append(num(AGE_STEP)).append(",\"distanceStep\":").append(DISTANCE_STEP)
                .append(",\"blindRange\":").append(num(NuclearBlast.BLIND_RANGE))
                .append(",\"flashRange\":").append(num(NuclearBlastTimeline.FLASH_RANGE))
                .append(",\"maxBlindTicks\":").append(NuclearBlast.MAX_BLIND_TICKS);

        json.append(",\"ages\":[");
        int steps = Math.round(NuclearBlastTimeline.LIFETIME / AGE_STEP);
        for (int i = 0; i <= steps; i++) {
            float a = i * AGE_STEP;
            if (i > 0) json.append(',');
            json.append('[').append(String.join(",",
                    num(NuclearBlastTimeline.capHeight(a, scale)), num(NuclearBlastTimeline.capRadius(a, scale)),
                    num(NuclearBlastTimeline.heat(a)), num(NuclearBlastTimeline.stem(a)),
                    num(NuclearBlastTimeline.opacity(a)), num(NuclearBlastTimeline.flatten(a)),
                    num(NuclearBlastTimeline.shockRadius(a, scale)), num(NuclearBlastTimeline.condensation(a)),
                    num(NuclearBlastTimeline.distortion(a)), num(NuclearBlastTimeline.surgeRadius(a, scale)),
                    num(NuclearBlastTimeline.surge(a)), num(NuclearBlastTimeline.flashTime(a)),
                    num(NuclearBlastTimeline.updraft(a)), num(NuclearBlastTimeline.circulation(a)))).append(']');
        }
        json.append("],\"ageFields\":[\"capHeight\",\"capRadius\",\"heat\",\"stem\",\"opacity\",\"flatten\",\"shock\","
                + "\"condensation\",\"distortion\",\"surgeRadius\",\"surge\",\"flashTime\",\"updraft\",\"circulation\"]");

        json.append(",\"distances\":[");
        for (int d = 0; d <= MAX_DISTANCE; d += DISTANCE_STEP) {
            if (d > 0) json.append(',');
            json.append('[').append(String.join(",",
                    num(NuclearBlastTimeline.flashReach(d)), num(NuclearBlastTimeline.arrival(d, scale)),
                    num(NuclearBlastTimeline.shake(d, scale)), Integer.toString(NuclearBlast.blindTicks(d, 1, false, crater)),
                    Integer.toString(NuclearBlast.blindTicks(d, 0, false, crater)))).append(']');
        }
        json.append("],\"distanceFields\":[\"flashReach\",\"arrival\",\"shake\",\"blindStaring\",\"blindSideways\"]");

        // the white-out depends only on how far into the blindness one is
        json.append(",\"whiteout\":[");
        for (int i = 0; i <= 120; i++) {
            if (i > 0) json.append(',');
            json.append(num(NuclearBlastTimeline.whiteout(i * 10, 1000)));
        }
        json.append("]}");
        Files.createDirectories(out.getParent());
        Files.writeString(out, json);
        System.out.println("nuclear blast timeline written to " + out);
    }

    private static String num(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e9) return Long.toString((long) v);
        return String.format(Locale.ROOT, "%.5g", v);
    }
}
