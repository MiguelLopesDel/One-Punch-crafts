package com.onepunchcrafts.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.BufferedReader;
import java.util.List;
import java.util.Optional;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/**
 * The Moon cut's calibration, read from whichever resource pack ships it.
 *
 * <p>The cut leaves the 3D Moon for four drawn panels of chapter 153. For the swap to be
 * invisible, the camera has to arrive with the 3D Moon exactly where the page drew it, so each
 * panel carries the circle of its drawn Moon. Those numbers live in
 * {@code assets/onepunchcrafts/garou_ascension/god_moon_panels.json}, written by
 * {@code tools/textures/god_moon_panels.py}; the mod ships no panels of its own, so without a
 * pack the cut falls back to the Moon standing in for itself.
 *
 * <p>Reloaded with the rest of the client resources, so {@code F3 + T} picks up a recalibration
 * without leaving the game.
 */
// RegisterClientReloadListenersEvent is a mod-bus event: on the Forge bus it never fires
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GarouMoonPanels {
    private static final ResourceLocation CALIBRATION =
            new ResourceLocation(MODID, "garou_ascension/god_moon_panels.json");

    /**
     * One drawn panel: the Moon's circle (centre in fractions of the panel's width and height,
     * radius in fractions of its width) and where the slow zoom travels, all measured on the
     * panel; then where the panel sits in the stacked texture, in fractions of the texture.
     */
    public record Panel(float moonX, float moonY, float moonRadius, float focusX, float focusY,
                        float zoom, float aspect, float u, float v, float width, float height) {
        public boolean hasMoon() { return moonRadius > 0; }
    }

    private static volatile List<Panel> panels = List.of();

    private GarouMoonPanels() {}

    /** The panels in the order they are shown, or empty when no pack supplies them. */
    public static List<Panel> panels() { return panels; }

    /** Whether the cut can use them: the first one, where the 3D Moon is matched, must show its Moon. */
    public static boolean present() { return !panels.isEmpty() && panels.get(0).hasMoon(); }

    @SubscribeEvent
    public static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((preparationBarrier, resourceManager, preparationsProfiler,
                                      reloadProfiler, backgroundExecutor, gameExecutor) ->
                preparationBarrier.wait(null).thenRunAsync(GarouMoonPanels::load, gameExecutor));
    }

    private static void load() {
        Minecraft minecraft = Minecraft.getInstance();
        Optional<Resource> resource = minecraft.getResourceManager().getResource(CALIBRATION);
        if (resource.isEmpty()) {
            panels = List.of();
            return;
        }
        try (BufferedReader reader = resource.get().openAsReader()) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray size = root.getAsJsonArray("size");
            float atlasWidth = size.get(0).getAsFloat();
            float atlasHeight = size.get(1).getAsFloat();
            JsonArray array = root.getAsJsonArray("panels");
            List<Panel> parsed = new java.util.ArrayList<>(array.size());
            for (JsonElement element : array) {
                JsonObject panel = element.getAsJsonObject();
                JsonObject moon = panel.getAsJsonObject("moon");
                JsonObject focus = panel.has("focus") ? panel.getAsJsonObject("focus") : null;
                float zoom = panel.has("zoom") ? panel.get("zoom").getAsFloat() : 1.0f;
                // its rectangle in the stacked texture, in pixels: x, y, width, height
                JsonArray rect = panel.getAsJsonArray("rect");
                float w = rect.get(2).getAsFloat();
                float h = rect.get(3).getAsFloat();
                // a panel with no drawn Moon (the limb out of frame) carries no "moon" object
                parsed.add(new Panel(
                        moon != null ? moon.get("x").getAsFloat() : 0.5f,
                        moon != null ? moon.get("y").getAsFloat() : 1.2f,
                        moon != null ? moon.get("r").getAsFloat() : 0,
                        focus != null ? focus.get("x").getAsFloat() : 0.5f,
                        focus != null ? focus.get("y").getAsFloat() : 0.4f,
                        Mth.clamp(zoom, 1.0f, 2.0f), w / h,
                        rect.get(0).getAsFloat() / atlasWidth, rect.get(1).getAsFloat() / atlasHeight,
                        w / atlasWidth, h / atlasHeight));
            }
            panels = List.copyOf(parsed.subList(0, Math.min(parsed.size(), 4)));
            com.onepunchcrafts.OnePunchCrafts.LOGGER.info(
                    "[onepunchcrafts] Moon cut calibrated from a resource pack: {} panels.", panels.size());
        } catch (Exception exception) {
            panels = List.of();
            com.onepunchcrafts.OnePunchCrafts.LOGGER.warn(
                    "[onepunchcrafts] Could not read {}; the Moon cut stays 3D.", CALIBRATION, exception);
        }
    }
}
