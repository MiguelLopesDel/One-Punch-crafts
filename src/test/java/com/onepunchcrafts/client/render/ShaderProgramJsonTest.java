package com.onepunchcrafts.client.render;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Minecraft only uploads the uniforms a program's JSON lists. One a shader declares but the JSON
 * leaves out stays zero without a word in the log: a missing ProjMat in the vertex shader collapses
 * the fullscreen quad and the whole pass comes out black.
 */
class ShaderProgramJsonTest {
    private static final Path PROGRAMS = Path.of("src/main/resources/assets/onepunchcrafts/shaders/program");
    private static final Pattern UNIFORM = Pattern.compile("^uniform\\s+(?!sampler)\\w+\\s+(\\w+)\\s*;", Pattern.MULTILINE);

    @Test
    void everyUniformTheShadersDeclareIsListedInTheirProgram() throws IOException {
        List<String> problems = new ArrayList<>();
        try (Stream<Path> files = Files.list(PROGRAMS)) {
            for (Path json : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                JsonObject program = JsonParser.parseString(Files.readString(json)).getAsJsonObject();
                Set<String> listed = new HashSet<>();
                for (JsonElement uniform : program.getAsJsonArray("uniforms"))
                    listed.add(uniform.getAsJsonObject().get("name").getAsString());
                String sources = source(program.get("vertex").getAsString(), ".vsh")
                        + source(program.get("fragment").getAsString(), ".fsh");
                Matcher matcher = UNIFORM.matcher(sources);
                while (matcher.find()) {
                    if (!listed.contains(matcher.group(1)))
                        problems.add(json.getFileName() + " does not list " + matcher.group(1));
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /** The mod's own shader for a program reference; vanilla ones are not checked. */
    private static String source(String reference, String extension) throws IOException {
        if (!reference.startsWith("onepunchcrafts:")) return "";
        Path file = PROGRAMS.resolve(reference.substring("onepunchcrafts:".length()) + extension);
        return Files.exists(file) ? Files.readString(file) : "";
    }
}
