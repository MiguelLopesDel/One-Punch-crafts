#version 150

#moj_import <fog.glsl>

uniform float GameTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec2 surfaceUv;
in vec4 surfaceControl;
in vec3 viewNormal;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 cell = floor(p);
    vec2 local = fract(p);
    local = local * local * (3.0 - 2.0 * local);
    return mix(mix(hash21(cell), hash21(cell + vec2(1.0, 0.0)), local.x),
            mix(hash21(cell + vec2(0.0, 1.0)), hash21(cell + vec2(1.0, 1.0)), local.x), local.y);
}

float fbm(vec2 p) {
    float value = 0.0;
    float weight = 0.56;
    for (int octave = 0; octave < 4; octave++) {
        value += noise(p) * weight;
        p = p * 2.03 + vec2(17.3, 9.2);
        weight *= 0.5;
    }
    return value;
}

float stars(vec2 uv) {
    // The texture is only 64px wide on a standard skin.  A lower density than
    // a skybox keeps individual stars legible instead of turning into noisy
    // glitter when projected onto an arm or a head.
    vec2 grid = uv * 18.0;
    vec2 cell = floor(grid);
    vec2 local = fract(grid) - 0.5;
    float chance = hash21(cell);
    vec2 seed = vec2(hash21(cell + 4.2), hash21(cell + 8.6)) - 0.5;
    float radius = mix(0.035, 0.095, hash21(cell + 2.7));
    float point = 1.0 - smoothstep(radius, radius * 1.85, length(local - seed));
    // Most cells are deliberately empty. Large stars are rarer still.
    point *= step(0.925, chance);
    point *= mix(0.70, 1.85, step(0.988, chance));
    return point;
}

void main() {
    float time = GameTime * 0.050;
    // Slow layers drift at different rates. The UVs are the real player skin
    // UVs, so this never leaks beyond a limb or disconnects at animation time.
    vec2 deepUv = surfaceUv * 6.4 + vec2(time * 0.018, -time * 0.013);
    vec2 cloudUv = surfaceUv * 4.25 + vec2(-time * 0.042, time * 0.027);
    float deep = fbm(deepUv);
    float cloud = fbm(cloudUv + deep * 0.45);
    // Deliberately broad, broken regions: a body should read as near-black at
    // first glance, then reveal distinct violet and cyan clouds on inspection.
    float nebula = smoothstep(0.40, 0.70, cloud) * smoothstep(0.42, 0.74, deep + cloud * 0.34);
    float cyanVein = smoothstep(0.56, 0.76, fbm(cloudUv * 1.8 + 11.4));
    float violetDust = smoothstep(0.60, 0.82, fbm(deepUv * 2.7 + vec2(41.0, 5.0)));
    // A few hot magenta pockets keep the material from collapsing into a
    // monochrome blue suit while still leaving most of the body near-black.
    float magentaCore = smoothstep(0.64, 0.84, fbm(cloudUv * 3.2 + vec2(7.0, 38.0))) * nebula;
    float starfield = stars(surfaceUv + vec2(time * 0.004, -time * 0.003));

    vec3 colour = vec3(0.002, 0.004, 0.016);
    colour += vec3(0.018, 0.052, 0.19) * smoothstep(0.30, 0.66, deep);
    colour = mix(colour, vec3(0.19, 0.028, 0.58), nebula * 0.92);
    colour += vec3(0.14, 0.025, 0.38) * violetDust * nebula * 0.52;
    colour = mix(colour, vec3(0.012, 0.62, 1.0), cyanVein * nebula * (0.84 - magentaCore * 0.48));
    colour += vec3(0.80, 0.025, 0.82) * magentaCore * 0.58;
    colour += vec3(0.88, 0.96, 1.00) * starfield;

    float limbPulse = clamp(surfaceControl.r, 0.0, 1.0);
    float transition = clamp(surfaceControl.g, 0.0, 1.0);
    float bodyFlash = clamp(surfaceControl.b, 0.0, 1.0);
    bool collapsing = surfaceControl.a < 0.75;
    float pulseFlicker = 0.72 + 0.28 * sin(GameTime * 0.65);
    colour = mix(colour, vec3(0.10, 0.86, 1.00), limbPulse * 0.68 * pulseFlicker);
    colour += vec3(0.82, 0.96, 1.0) * limbPulse * limbPulse * 0.62;

    // Entry reads as deep space opening from black, not as an aura growing
    // away from the body. Exit reverses that material state on the same mesh.
    float cosmicBloom = smoothstep(0.05, 0.78, transition) * (0.72 + 0.28 * sin(GameTime * 0.46));
    vec3 entryColour = mix(vec3(0.006, 0.001, 0.022), vec3(0.18, 0.76, 1.0), nebula * 0.62 + cyanVein * 0.24);
    entryColour += vec3(0.76, 0.08, 0.94) * magentaCore * 0.44 + vec3(1.0) * starfield * 1.25;
    colour = collapsing ? mix(colour, vec3(0.001, 0.002, 0.006), cosmicBloom) : mix(colour, entryColour, cosmicBloom * 0.82);

    // A 1–2 frame strong-hit inversion: white body, black star cut-outs, then
    // it immediately collapses back into the dark cosmic material.
    vec3 inverted = vec3(0.96) - vec3(starfield * 0.88);
    colour = mix(colour, inverted, bodyFlash * 0.94);

    float facing = clamp(abs(normalize(viewNormal).z), 0.0, 1.0);
    float rim = pow(1.0 - facing, 5.2);
    vec3 rimColour = mix(vec3(0.06, 0.66, 1.0), vec3(0.95, 0.99, 1.0), max(limbPulse, bodyFlash));
    colour += rimColour * rim * (0.56 + limbPulse * 0.78 + bodyFlash * 0.66);

    fragColor = linear_fog(vec4(colour, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
}
