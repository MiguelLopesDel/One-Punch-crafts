package com.onepunchcrafts.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Writes the ascension cinematic as GarouAscensionScript computes it, frame by frame, for the
 * browser preview (tools/cinematic-preview): the preview plays these frames instead of keeping a
 * port of the script, so it always shows exactly what the game does.
 *
 * <p>Run by {@code ./gradlew dumpAscensionFrames} (which tools/cinematic-preview/build.py calls):
 * {@code <out.json> <stage anchor x,y,z> [<god_moon_panels.json>]}. Without the pack's layout only
 * the 3D-only Moon is written.
 */
public final class GarouAscensionFrameDump {
    /** Ticks between frames; the preview interpolates in between. */
    static final float STEP = 0.5f;
    static final float ASPECT = 16 / 9f;

    private GarouAscensionFrameDump() {}

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args[0]);
        String[] anchor = args[1].split(",");
        GarouAscensionScript.Stage stage = new GarouAscensionScript.Stage(new Vec3(Double.parseDouble(anchor[0]),
                Double.parseDouble(anchor[1]), Double.parseDouble(anchor[2])), new Vec3(0, 0, 1));
        List<GarouMoonPanels.Panel> panels = args.length > 2 && Files.exists(Path.of(args[2]))
                ? readLayout(Path.of(args[2])) : List.of();

        StringBuilder json = new StringBuilder();
        json.append("{\"step\":").append(STEP).append(",\"moonElevation\":").append(num(GarouAscensionScript.MOON_ELEVATION))
                .append(",\"variants\":{\"plain\":");
        frames(json, stage, List.of());
        if (!panels.isEmpty()) {
            json.append(",\"panels\":");
            frames(json, stage, panels);
        }
        json.append("}}");
        Files.createDirectories(out.getParent());
        Files.writeString(out, json);
        System.out.println("frames written to " + out + (panels.isEmpty() ? "" : " (with " + panels.size() + " panels)"));
    }

    /** The pack's layout, parsed as GarouMoonPanels does in the game. */
    static List<GarouMoonPanels.Panel> readLayout(Path file) throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        JsonArray size = root.getAsJsonArray("size");
        float width = size.get(0).getAsFloat();
        float height = size.get(1).getAsFloat();
        List<GarouMoonPanels.Panel> panels = new ArrayList<>();
        for (var element : root.getAsJsonArray("panels")) {
            JsonObject panel = element.getAsJsonObject();
            JsonObject moon = panel.has("moon") ? panel.getAsJsonObject("moon") : null;
            JsonObject focus = panel.getAsJsonObject("focus");
            JsonArray rect = panel.getAsJsonArray("rect");
            float w = rect.get(2).getAsFloat();
            float h = rect.get(3).getAsFloat();
            panels.add(new GarouMoonPanels.Panel(moon == null ? 0.5f : moon.get("x").getAsFloat(),
                    moon == null ? 1.2f : moon.get("y").getAsFloat(), moon == null ? 0 : moon.get("r").getAsFloat(),
                    focus.get("x").getAsFloat(), focus.get("y").getAsFloat(), panel.get("zoom").getAsFloat(), w / h,
                    rect.get(0).getAsFloat() / width, rect.get(1).getAsFloat() / height, w / width, h / height));
        }
        return panels;
    }

    private static void frames(StringBuilder json, GarouAscensionScript.Stage stage, List<GarouMoonPanels.Panel> panels) {
        float release = GarouAscensionScript.BUILDUP;
        float end = release + GarouAscensionScript.RELEASE_TAIL;
        json.append('[');
        for (float t = 0; t <= end; t += STEP) {
            if (t > 0) json.append(',');
            frame(json, GarouAscensionScript.frame(stage, t, release, panels, ASPECT));
        }
        json.append(']');
    }

    private static void frame(StringBuilder json, GarouAscensionScript.Frame f) {
        json.append("{\"beat\":\"").append(f.beat()).append('"');
        var shot = f.shot();
        json.append(",\"shot\":{\"position\":").append(vec(shot.position())).append(",\"yaw\":").append(num(shot.yaw()))
                .append(",\"pitch\":").append(num(shot.pitch())).append(",\"roll\":").append(num(shot.roll()))
                .append(",\"fov\":").append(num(shot.fov())).append(",\"weight\":").append(num(shot.weight())).append('}');
        if (f.space() != null) {
            var s = f.space();
            json.append(",\"space\":{\"eye\":").append(vec(s.eye())).append(",\"target\":").append(vec(s.target()))
                    .append(",\"fov\":").append(num(s.fov())).append(",\"god\":").append(vec(s.god()))
                    .append(",\"godScale\":").append(num(s.godScale())).append(",\"figure\":").append(num(s.figure()))
                    .append(",\"point\":").append(num(s.point())).append(",\"galaxy\":").append(num(s.galaxy()))
                    .append(",\"universe\":").append(num(s.universe())).append(",\"web\":").append(num(s.web()))
                    .append(",\"emerge\":").append(num(s.emerge())).append(",\"moonSky\":").append(num(s.moonSky()))
                    .append(",\"up\":").append(vec(s.up())).append('}');
        }
        if (f.panel() != null) {
            var p = f.panel();
            json.append(",\"panel\":{\"index\":").append(p.index()).append(",\"next\":").append(p.next())
                    .append(",\"blend\":").append(num(p.blend())).append(",\"mix\":").append(num(p.mix()))
                    .append(",\"grade\":").append(num(p.grade())).append(",\"gradeIndex\":").append(p.gradeIndex())
                    .append(",\"centreX\":").append(num(p.centreX())).append(",\"centreY\":").append(num(p.centreY()))
                    .append(",\"height\":").append(num(p.height())).append(",\"nextCentreX\":").append(num(p.nextCentreX()))
                    .append(",\"nextCentreY\":").append(num(p.nextCentreY())).append(",\"nextHeight\":").append(num(p.nextHeight()))
                    .append(",\"bars\":").append(num(p.bars())).append('}');
        }
        if (f.streak() != null) {
            var s = f.streak();
            json.append(",\"streak\":{\"from\":").append(vec(s.from())).append(",\"to\":").append(vec(s.to()))
                    .append(",\"head\":").append(num(s.head())).append(",\"visible\":").append(num(s.visible()))
                    .append(",\"god\":").append(s.god()).append('}');
        }
        if (f.walk() != null) {
            var w = f.walk();
            json.append(",\"walk\":{\"feet\":").append(vec(w.feet())).append(",\"height\":").append(num(w.height()))
                    .append(",\"stride\":").append(num(w.stride())).append(",\"visible\":").append(num(w.visible())).append('}');
        }
        if (f.gifts() != null) {
            var g = f.gifts();
            json.append(",\"gifts\":{\"sun\":").append(vec(g.sun())).append(",\"moon\":").append(vec(g.moon()))
                    .append(",\"radius\":").append(num(g.radius())).append(",\"visible\":").append(num(g.visible()))
                    .append(",\"crush\":").append(num(g.crush())).append('}');
        }
        json.append(",\"skyDark\":").append(num(f.skyDark())).append(",\"typhoon\":").append(num(f.typhoon()))
                .append(",\"arrivalFlash\":").append(num(f.arrivalFlash())).append(",\"meteor\":").append(num(f.meteor()))
                .append(",\"ink\":").append(num(f.ink())).append(",\"speedLines\":").append(num(f.speedLines()))
                .append(",\"flash\":").append(num(f.flash())).append(",\"invert\":").append(num(f.invert()))
                .append(",\"moonText\":").append(num(f.moonText())).append(",\"title\":").append(num(f.title()))
                .append(",\"veil\":").append(num(f.veil())).append(",\"veilRise\":").append(num(f.veilRise()))
                .append(",\"spaceMix\":").append(num(f.spaceMix())).append('}');
    }

    private static String num(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e9) return Long.toString((long) v);
        return String.format(Locale.ROOT, "%.6g", v);
    }

    private static String vec(Vec3 v) {
        return "[" + num(v.x) + "," + num(v.y) + "," + num(v.z) + "]";
    }
}
