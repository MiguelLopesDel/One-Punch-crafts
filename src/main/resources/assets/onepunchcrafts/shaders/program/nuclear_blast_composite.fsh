#version 330 core

// Puts the nuclear blast over the finished frame, at full resolution: the shock wave bending the
// image as it runs out, the fireball's light on the land and on the sky, the cloud from
// nuclear_blast_volume (half resolution, filtered), the bloom around the fireball, the flash, and
// for a player who looked into the flash, the white-out. Positions are camera-relative (in blocks):
// BlastRel is ground zero.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform sampler2D VolumeSampler;

uniform mat4 InvProjMat;
uniform mat4 InvViewMat;
uniform vec2 OutSize;

uniform vec3 BlastRel;
uniform float Scale;
// x: height of the fireball centre, y: its radius, z: heat (1 white-hot .. 0 cold), w: unused
uniform vec4 Fireball;
// x: shock radius, y: condensation shell opacity, z: distortion strength, w: unused
uniform vec4 Shock;
// ground zero on screen (x, y) and whether it is in front of the camera (z)
uniform vec3 BlastScreen;
uniform float Flash;
uniform float Blind;
uniform float SkyLight;

in vec2 texCoord;
out vec4 fragColor;

vec3 heatColour(float h) {
    vec3 c = mix(vec3(0.35, 0.03, 0.01), vec3(1.0, 0.33, 0.04), smoothstep(0.0, 0.45, h));
    c = mix(c, vec3(1.0, 0.78, 0.35), smoothstep(0.4, 0.75, h));
    return mix(c, vec3(1.0, 0.97, 0.9), smoothstep(0.75, 1.0, h));
}

/** Light brighter than the screen can show burns into white instead of clipping to a flat colour. */
vec3 highlights(vec3 c) {
    vec3 over = max(c - 1.0, 0.0);
    float excess = max(max(over.r, over.g), over.b);
    return mix(min(c, 1.0), vec3(1.0), clamp(excess * 0.6, 0.0, 1.0));
}

void main() {
    vec3 rd = normalize((InvViewMat * vec4((InvProjMat * vec4(texCoord * 2.0 - 1.0, 1.0, 1.0)).xyz, 0.0)).xyz);
    float depth = texture(DepthSampler, texCoord).r;
    bool sky = depth >= 1.0;
    float sceneDist = 1e9;
    vec3 world = rd * 1e9;
    if (!sky) {
        vec4 h = InvProjMat * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
        vec3 v = h.xyz / h.w;
        sceneDist = length(v);
        world = rd * sceneDist;
    }

    // the shock front bends the light where the view grazes it, and where it runs over the ground
    vec2 uv = texCoord;
    if (Shock.z > 0.001) {
        float width = Scale * 0.12;
        float b = dot(BlastRel, rd);
        float closest = length(BlastRel - rd * b);
        // (squared by hand: pow() of a negative number is undefined, NaN on some drivers)
        float ka = (closest - Shock.x) / width;
        float k = (b > 0.0 && b < sceneDist + width) ? exp(-ka * ka) : 0.0;
        if (!sky) {
            float kg = (length(world - BlastRel) - Shock.x) / width;
            k = max(k, exp(-kg * kg));
        }
        vec2 away = texCoord - BlastScreen.xy;
        away = BlastScreen.z > 0.5 && dot(away, away) > 1e-6 ? normalize(away) : vec2(0.0, 1.0);
        uv += away * k * Shock.z * 0.012;
    }
    vec3 scene = texture(DiffuseSampler, uv).rgb;

    // the fireball's light on everything around it, and on the sky
    vec3 fire = BlastRel + vec3(0.0, Fireball.x, 0.0);
    vec3 fireLight = heatColour(Fireball.z) * Fireball.z;
    if (!sky) {
        vec3 toFire = world - fire;
        float near = Fireball.y * Fireball.y / (dot(toFire, toFire) + Fireball.y * Fireball.y);
        scene += scene * fireLight * min(near * 3.0, 1.5);
    } else {
        float c = dot(rd, normalize(fire));
        scene += fireLight * 0.18 * smoothstep(0.75, 1.0, c);
    }

    // the cloud
    // a 3x3 tent filter over the low-resolution march: its dither (a diagonal pattern, which a
    // smaller filter leaves as a visible weave once scaled up) blends into smooth smoke
    vec2 texel = 1.0 / vec2(textureSize(VolumeSampler, 0));
    vec4 volume = vec4(0.0);
    for (int y = -1; y <= 1; y++)
        for (int x = -1; x <= 1; x++)
            volume += texture(VolumeSampler, texCoord + vec2(x, y) * texel) * float((2 - abs(x)) * (2 - abs(y)));
    volume /= 16.0;
    vec3 col = scene * (1.0 - volume.a) + volume.rgb;

    // bloom around the fireball, dimmed where terrain stands in front of it
    float fireDist = length(fire);
    float cosAng = dot(rd, fire / max(fireDist, 1e-3));
    float ang = sqrt(max(0.0, 2.0 * (1.0 - cosAng)));
    float size = Fireball.y / max(fireDist, 1.0);
    float glow = Fireball.z * size * size / (ang * ang + size * size * 0.4);
    if (sceneDist < fireDist - Fireball.y) glow *= 0.25;
    col += heatColour(Fireball.z) * glow * 1.2;

    // the flash
    col += vec3(1.0, 0.97, 0.92) * Flash * 2.5;
    col = highlights(col);

    // white-out for a player who looked into it
    col = mix(col, vec3(1.0, 0.99, 0.96), Blind);
    fragColor = vec4(col, 1.0);
}
