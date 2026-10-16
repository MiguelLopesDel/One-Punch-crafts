package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.onepunchcrafts.OnePunchCrafts;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Development only: saves what the nuclear blast's post chain really gets and gives, so a frame from
 * the game can be replayed through the same shaders outside it. On the first blast of a session,
 * at a few ages, it writes to {@code run/nuclear-capture/<age>/}: the frame and the depth buffer the
 * chain reads (depth as raw floats), the volume pass's output, the finished frame, and every
 * uniform. Never runs in a released build, and in development only when asked for with
 * {@code -Donepunchcrafts.nuclearCapture=true}: reading the whole frame and depth back from the GPU
 * and encoding them on the render thread freezes the game for a moment, three times.
 */
final class NuclearBlastCapture {
    private static final float[] AGES = {0.5f, 2f, 6f};
    private static final boolean ENABLED = !FMLEnvironment.production && Boolean.getBoolean("onepunchcrafts.nuclearCapture");
    private static int next;
    private static boolean done;
    private static Path pending;

    private NuclearBlastCapture() {}

    /** The folder to capture this frame into, before the chain runs, or null when nothing is due. */
    static Path before(float age, Map<String, Object> uniforms) {
        pending = null;
        if (!ENABLED || done || next >= AGES.length || age < AGES[next]) return null;
        Path folder = Minecraft.getInstance().gameDirectory.toPath()
                .resolve("nuclear-capture").resolve(String.format(Locale.ROOT, "%05.2f", AGES[next]));
        next++;
        if (next >= AGES.length) done = true;
        try {
            Files.createDirectories(folder);
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            colour(main.getColorTextureId(), main.width, main.height, folder.resolve("scene.png"));
            depth(main.getDepthTextureId(), main.width, main.height, folder.resolve("depth.f32"));
            Files.writeString(folder.resolve("uniforms.json"), json(uniforms, main.width, main.height));
            pending = folder;
        } catch (IOException | RuntimeException exception) {
            OnePunchCrafts.LOGGER.warn("[onepunchcrafts] nuclear capture failed", exception);
        }
        return pending;
    }

    /** After the chain ran: the volume pass's own output and the finished frame. */
    static void after(RenderTarget volume) {
        if (pending == null) return;
        try {
            if (volume != null) colour(volume.getColorTextureId(), volume.width, volume.height, pending.resolve("volume.png"));
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            colour(main.getColorTextureId(), main.width, main.height, pending.resolve("final.png"));
            OnePunchCrafts.LOGGER.info("[onepunchcrafts] nuclear blast frame captured to {}", pending);
        } catch (IOException | RuntimeException exception) {
            OnePunchCrafts.LOGGER.warn("[onepunchcrafts] nuclear capture failed", exception);
        }
        pending = null;
    }

    private static void colour(int texture, int width, int height, Path file) throws IOException {
        try (NativeImage image = new NativeImage(width, height, false)) {
            RenderSystem.bindTexture(texture);
            image.downloadTexture(0, false);
            image.flipY();
            image.writeToFile(file);
        }
    }

    /** The depth buffer as width × height little-endian floats, bottom row first (as GL keeps it). */
    private static void depth(int texture, int width, int height, Path file) throws IOException {
        FloatBuffer values = MemoryUtil.memAllocFloat(width * height);
        try {
            RenderSystem.bindTexture(texture);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, values);
            ByteBuffer bytes = ByteBuffer.allocate(width * height * 4).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < width * height; i++) bytes.putFloat(values.get(i));
            bytes.flip();
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                channel.write(bytes);
            }
        } finally {
            MemoryUtil.memFree(values);
        }
    }

    private static String json(Map<String, Object> uniforms, int width, int height) {
        Map<String, Object> all = new LinkedHashMap<>();
        all.put("width", width);
        all.put("height", height);
        all.putAll(uniforms);
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : all.entrySet()) {
            if (!first) out.append(',');
            first = false;
            out.append('"').append(entry.getKey()).append("\":").append(value(entry.getValue()));
        }
        return out.append('}').toString();
    }

    private static String value(Object value) {
        if (value instanceof Matrix4f matrix) {
            float[] columns = new float[16];
            matrix.get(columns);
            return array(columns);
        }
        if (value instanceof float[] floats) return array(floats);
        if (value instanceof Number number) return String.format(Locale.ROOT, "%.7g", number.doubleValue());
        return '"' + value.toString() + '"';
    }

    private static String array(float[] floats) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < floats.length; i++) {
            if (i > 0) out.append(',');
            out.append(String.format(Locale.ROOT, "%.7g", floats[i]));
        }
        return out.append(']').toString();
    }
}
