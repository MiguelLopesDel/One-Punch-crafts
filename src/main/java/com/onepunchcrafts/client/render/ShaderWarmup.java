package com.onepunchcrafts.client.render;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.preprocessor.GlslPreprocessor;
import com.onepunchcrafts.OnePunchCrafts;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/**
 * Compiles the mod's post-processing shaders on a background thread as soon as the client starts.
 *
 * <p>Minecraft compiles a post chain's programs on the render thread when it builds the chain, and
 * the big ones (the ascension's, the nuclear blast's) take a noticeable while on an integrated GPU. A
 * hidden 1×1 window gives this thread a GL context shared with the game's; it compiles and links the
 * same programs, from the same text Minecraft will hand the driver (run through the same
 * preprocessor), so when the game gets to them the driver finds them in its shader cache. It touches
 * nothing of the game's: the programs it makes are deleted, and any failure just leaves the game to
 * compile them itself, as before.
 */
@Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ShaderWarmup {
    private ShaderWarmup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // The render thread got its GL context before the mod loaded: give it a whole JNI table (LwjglJniTableFix).
        if (com.onepunchcrafts.client.LwjglJniTableFix.needed())
            event.enqueueWork(() -> OnePunchCrafts.LOGGER.info("[onepunchcrafts] render thread JNI table repaired: {}",
                    com.onepunchcrafts.client.LwjglJniTableFix.repairCurrentThread()));
        // GLFW windows can only be made on the main thread; the compiling happens elsewhere
        event.enqueueWork(ShaderWarmup::start);
    }

    private static void start() {
        long gameWindow = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CLIENT_API, GLFW.GLFW_OPENGL_API);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);
        long window = GLFW.glfwCreateWindow(1, 1, "onepunchcrafts shader warm-up", 0L, gameWindow);
        GLFW.glfwDefaultWindowHints();
        if (window == 0L) {
            OnePunchCrafts.LOGGER.info("[onepunchcrafts] no shared GL context for shader warm-up; the game compiles them as usual");
            return;
        }
        Thread thread = new Thread(() -> warm(window), "onepunchcrafts shader warm-up");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        thread.start();
    }

    private static void warm(long window) {
        long started = System.nanoTime();
        int compiled = 0;
        try {
            GLFW.glfwMakeContextCurrent(window);
            GL.createCapabilities();
            for (Program program : programs()) {
                if (compile(program)) compiled++;
            }
            GL11.glFinish();
        } catch (Throwable throwable) {
            OnePunchCrafts.LOGGER.warn("[onepunchcrafts] shader warm-up stopped early", throwable);
        } finally {
            GLFW.glfwMakeContextCurrent(0L);
            GL.setCapabilities(null);
            Minecraft.getInstance().execute(() -> GLFW.glfwDestroyWindow(window));
        }
        OnePunchCrafts.LOGGER.info("[onepunchcrafts] warmed {} shader programs in the background in {} ms",
                compiled, (System.nanoTime() - started) / 1_000_000);
    }


    /** A program as an EffectInstance builds it: its vertex and fragment sources. */
    private record Program(String name, String vertex, String fragment) {}

    /** Every program a pass of one of the mod's post chains uses, once each. */
    private static List<Program> programs() throws IOException {
        Path posts = ModList.get().getModFileById(MODID).getFile().findResource("assets", MODID, "shaders", "post");
        Map<String, Program> programs = new LinkedHashMap<>();
        List<Path> chains;
        try (Stream<Path> files = Files.list(posts)) {
            chains = files.filter(file -> file.toString().endsWith(".json")).sorted().toList();
        }
        for (Path chain : chains) {
            JsonObject root = JsonParser.parseString(Files.readString(chain)).getAsJsonObject();
            if (!root.has("passes")) continue;
            for (JsonElement pass : root.getAsJsonArray("passes")) {
                String name = pass.getAsJsonObject().get("name").getAsString();
                if (programs.containsKey(name)) continue;
                Program program = program(name);
                if (program != null) programs.put(name, program);
            }
        }
        return new ArrayList<>(programs.values());
    }

    private static Program program(String name) throws IOException {
        Location location = Location.of(name);
        String json = read(location.path("shaders/program/", ".json"));
        if (json == null) return null;
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String vertex = read(Location.of(root.get("vertex").getAsString()).path("shaders/program/", ".vsh"));
        String fragment = read(Location.of(root.get("fragment").getAsString()).path("shaders/program/", ".fsh"));
        if (vertex == null || fragment == null) return null;
        return new Program(name, vertex, fragment);
    }

    private record Location(String namespace, String path) {
        static Location of(String id) {
            int colon = id.indexOf(':');
            return colon < 0 ? new Location("minecraft", id) : new Location(id.substring(0, colon), id.substring(colon + 1));
        }

        String path(String folder, String extension) {
            return "/assets/" + namespace + "/" + folder + path + extension;
        }
    }

    private static String read(String resource) throws IOException {
        try (InputStream stream = ShaderWarmup.class.getResourceAsStream(resource)) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The text the driver gets, exactly as for an EffectProgram (which allows no imports). */
    private static String[] preprocess(String source) {
        return new GlslPreprocessor() {
            @Override
            public String applyImport(boolean relative, String path) {
                return null;
            }
        }.process(source).toArray(new String[0]);
    }

    private static boolean compile(Program program) {
        int vertex = shader(GL20.GL_VERTEX_SHADER, program.vertex());
        int fragment = shader(GL20.GL_FRAGMENT_SHADER, program.fragment());
        int id = GL20.glCreateProgram();
        try {
            if (vertex == 0 || fragment == 0) return false;
            GL20.glAttachShader(id, vertex);
            GL20.glAttachShader(id, fragment);
            // as EffectInstance links: no attribute locations fixed beforehand, so the link matches
            GL20.glLinkProgram(id);
            return GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) != GL11.GL_FALSE;
        } finally {
            GL20.glDeleteProgram(id);
            if (vertex != 0) GL20.glDeleteShader(vertex);
            if (fragment != 0) GL20.glDeleteShader(fragment);
        }
    }

    private static int shader(int type, String source) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, preprocess(source));
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }
}
