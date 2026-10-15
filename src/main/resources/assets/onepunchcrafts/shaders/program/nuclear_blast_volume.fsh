#version 330 core

// The nuclear blast's volume, at 0.3 of the screen's resolution: the fireball, which rises and opens
// into the mushroom cap, the stem of dust under it, the ground surge running out with the shock, and
// the condensation shell. Written premultiplied (colour, coverage) for nuclear_blast_composite.
//
// Every size comes from NuclearBlastTimeline on the CPU, so here there is only the shape. The ray is
// marched only across the blast's bounding box and stops at the terrain, with a step count that
// follows the box's length on screen, so a far cloud or an empty sky cost almost nothing; the march
// leaves as soon as the cloud is opaque. Positions are camera-relative (in blocks): BlastRel is
// ground zero.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;

uniform mat4 InvProjMat;
uniform mat4 InvViewMat;
uniform vec2 OutSize;

uniform vec3 BlastRel;
uniform float Scale;
uniform float Age;
// x: height of the fireball/cap centre, y: its radius, z: heat (1 white-hot .. 0 cold), w: unused
uniform vec4 Fireball;
// x: shock radius, y: condensation shell opacity, z: distortion strength, w: unused
uniform vec4 Shock;
// x: stem (0..1), y: opacity (0..1), z: how far the cap has flattened (0..1), w: unused
uniform vec4 Cloud;
// x: ground surge radius, y: its strength
uniform vec2 Surge;
uniform float SkyLight;

in vec2 texCoord;
out vec4 fragColor;

// where the light comes from: high in the sky, from one side
const vec3 SUN = vec3(0.45, 0.78, 0.43);
// turns the noise off the world's axes, so its lattice never shows as little cubes
const mat3 TURN = mat3(0.00, 0.80, 0.60, -0.80, 0.36, -0.48, -0.60, -0.48, 0.64);

// ---------------------------------------------------------------- noise

float hash13(vec3 p) {
    uvec3 q = uvec3(ivec3(floor(p)) + 32768);
    uint h = q.x * 1597334677u ^ q.y * 3812015801u ^ q.z * 2798796415u;
    h = (h ^ (h >> 15u)) * 2246822519u;
    return float(h ^ (h >> 13u)) * (1.0 / 4294967295.0);
}

float noise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(hash13(i), hash13(i + vec3(1, 0, 0)), f.x);
    float b = mix(hash13(i + vec3(0, 1, 0)), hash13(i + vec3(1, 1, 0)), f.x);
    float c = mix(hash13(i + vec3(0, 0, 1)), hash13(i + vec3(1, 0, 1)), f.x);
    float d = mix(hash13(i + vec3(0, 1, 1)), hash13(i + vec3(1, 1, 1)), f.x);
    return mix(mix(a, b, f.y), mix(c, d, f.y), f.z);
}

// ---------------------------------------------------------------- shape

/** Fire colour for a heat in 0..1: dark red, orange, yellow, white; brighter than 1 when hot. */
vec3 heatColour(float h) {
    vec3 c = mix(vec3(0.35, 0.03, 0.01), vec3(1.0, 0.33, 0.04), smoothstep(0.0, 0.45, h));
    c = mix(c, vec3(1.0, 0.78, 0.35), smoothstep(0.4, 0.75, h));
    c = mix(c, vec3(1.0, 0.97, 0.9), smoothstep(0.75, 1.0, h));
    return c * (0.5 + 6.0 * h * h);
}

/**
 * How far inside the cloud a point is, without the noise: above 0 inside. `head` returns how much of
 * that is the fireball/cap, which is what glows.
 */
float shape(vec3 p, out float head, out float collar) {
    float rho = length(p.xz);
    float capH = Fireball.x;
    float capR = max(Fireball.y, 0.01);
    vec3 c = p - vec3(0.0, capH, 0.0);

    // a ball that flattens into a cap: a dome over a rolling ring (the toroidal vortex)
    float flatten = Cloud.z;
    // (big clouds end wider than tall)
    float ball = 1.0 - length(c / vec3(capR, capR * mix(1.0, 0.5, flatten), capR));
    float ring = 1.0 - length(vec2(rho - capR * 0.6, c.y * 1.35)) / (capR * 0.48);
    float dome = 1.0 - length((c - vec3(0.0, capR * 0.1, 0.0)) / vec3(capR * 0.85, capR * 0.38, capR * 0.85));
    head = mix(ball, max(ring, dome), flatten);

    // the stem, wide where it leaves the ground, narrowing under the cap
    float stemR = Scale * 0.26 * (1.0 + 0.9 * exp(-max(p.y, 0.0) / (Scale * 0.12)));
    // it flares as it is drawn up into the cap
    stemR *= 1.0 + 1.6 * smoothstep(capH - capR * 1.1, capH - capR * 0.1, p.y);
    // (fading in by thinning, so that a stem not yet there is outside everywhere, not on the edge)
    float stem = 1.0 - rho / (stemR * max(Cloud.x, 0.001)) - 2.0 * (1.0 - Cloud.x);
    // it ends inside the cap rather than poking through its underside
    stem -= 2.0 * smoothstep(capH - capR * 0.2, capH + capR * 0.3, p.y);

    // the ground surge: a ring of dust riding the shock out, and the pile at the base
    float behind = clamp(1.0 - rho / max(Surge.x, 1.0), 0.0, 1.0);
    float skirtH = Scale * (0.08 + 0.2 * behind);
    float front = (rho - Surge.x) / (Scale * 0.3);
    float wall = exp(-front * front) + 0.5 * behind;
    float pile = exp(-rho / (Scale * 0.6));
    float surge = Surge.y * (0.8 * wall * exp(-max(p.y, 0.0) / skirtH) + 0.8 * pile * exp(-max(p.y, 0.0) / (Scale * 0.2))) - 0.45;

    // the condensation collar: a white ring that forms around the stem as the cap rises, then fades
    float collarAge = smoothstep(2.0, 3.5, Age) * (1.0 - smoothstep(7.0, 11.0, Age));
    float collarR = capR * (0.55 + 0.25 * smoothstep(2.0, 8.0, Age));
    collar = collarAge > 0.0
            ? 0.7 * (1.0 - length(vec2(rho - collarR, (p.y - capH * 0.52) * 2.2)) / (capR * 0.16)) - (1.0 - collarAge) * 1.5
            : -1.0;

    return max(max(head, collar), max(stem, surge));
}

void main() {
    vec3 rd = normalize((InvViewMat * vec4((InvProjMat * vec4(texCoord * 2.0 - 1.0, 1.0, 1.0)).xyz, 0.0)).xyz);
    float depth = texture(DepthSampler, texCoord).r;
    float sceneDist = 1e9;
    if (depth < 1.0) {
        vec4 h = InvProjMat * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
        sceneDist = length(h.xyz / h.w);
    }

    vec3 col = vec3(0.0);
    float trans = 1.0;

    // the box around everything that can be in the cloud
    float capTop = Fireball.x + Fireball.y * 1.1;
    float halfW = max(max(Fireball.y * 1.25, Surge.x + Scale * 0.6), Scale * 0.3);
    vec3 lo = BlastRel + vec3(-halfW, -Scale * 0.05, -halfW);
    vec3 hi = BlastRel + vec3(halfW, capTop, halfW);
    vec3 inv = 1.0 / rd;
    vec3 t0s = (lo) * inv;
    vec3 t1s = (hi) * inv;
    vec3 tmin = min(t0s, t1s);
    vec3 tmax = max(t0s, t1s);
    float t0 = max(max(max(tmin.x, tmin.y), tmin.z), 0.0);
    float t1 = min(min(min(tmax.x, tmax.y), tmax.z), sceneDist);

    // condensation shell: its near side goes over the cloud, its far side under it
    float shellNear = -1.0, shellFar = -1.0, shellA = 0.0, shellB = 0.0;
    if (Shock.y > 0.001) {
        float b = dot(BlastRel, rd);
        float d2 = dot(BlastRel, BlastRel) - b * b;
        float r2 = Shock.x * Shock.x;
        if (d2 < r2) {
            float s = sqrt(r2 - d2);
            shellNear = b - s;
            shellFar = b + s;
            float edge = sqrt(d2 / r2); // 1 where the ray grazes the shell
            float thick = 0.15 + 0.85 * pow(edge, 4.0);
            vec3 pn = shellNear * rd - BlastRel;
            vec3 pf = shellFar * rd - BlastRel;
            float nn = noise3(pn / (Scale * 0.25));
            float nf = noise3(pf / (Scale * 0.25));
            shellA = (shellNear > 0.0 && shellNear < sceneDist && pn.y > 0.0) ? Shock.y * thick * (0.6 + 0.6 * nn) : 0.0;
            shellB = (shellFar > 0.0 && shellFar < sceneDist && pf.y > 0.0) ? Shock.y * thick * (0.6 + 0.6 * nf) : 0.0;
        }
    }
    vec3 shellCol = mix(vec3(0.75, 0.78, 0.82), vec3(1.0), SkyLight) * (0.6 + 0.4 * SkyLight);
    if (shellA > 0.0 && shellNear < t0 + 1.0) {
        col += trans * shellA * shellCol;
        trans *= 1.0 - shellA;
        shellA = 0.0;
    }

    if (t1 > t0 && Cloud.y > 0.001) {
        float len = t1 - t0;
        // as many steps as the stretch deserves on screen: few for a far, small cloud
        float pixels = len / max(t0, 1.0) * OutSize.y;
        int steps = int(clamp(pixels / 6.0, 10.0, 20.0));
        // but never coarser than a twentieth of the blast's size: in smoke this dense a coarse step
        // is opaque on its own, and one sample then decides the whole pixel (bands, weave). Empty
        // air is strided over and dense smoke ends the march early, so the extra steps stay cheap
        float dt = min(len / float(steps), Scale * 0.07);
        // ordered 2x2 dither of where the steps fall: the composite's 3x3 tent filter (weights 1-2-1)
        // averages a 2-periodic pattern exactly, so the four offsets merge into one smooth result
        // with nothing left of the pattern (a noise dither made for temporal accumulation, which
        // this has not, leaves a visible weave)
        ivec2 cell = ivec2(gl_FragCoord.xy) & 1;
        float jitter = (float(cell.x * 2 + cell.y * 3 - (cell.x * cell.y) * 4) + 0.5) * 0.25;
        float t = t0 + dt * jitter;
        // dense: a few dozen blocks of cloud already hide what is behind it
        float sigma = 26.0 / Scale;
        float noiseScale = 1.0 / (Scale * 0.22);
        bool detailed = t0 < Scale * 12.0;
        vec3 flow = vec3(0.0, -Age * 0.10, Age * 0.025);
        vec3 fireCentre = vec3(0.0, Fireball.x, 0.0);
        vec3 lightDir = normalize(SUN);
        // at night the cloud is still seen: by the moon, and by its own fire
        float ambient = 0.28 + 0.62 * SkyLight;
        vec3 skyFill = vec3(0.32, 0.36, 0.44) * ambient;
        vec3 sunLight = vec3(1.0, 0.93, 0.82) * (0.15 + 1.1 * SkyLight);
        // the hot cap is reddish brown (nitrogen oxides) and turns white as it cools and condenses;
        // the stem and the ground dust are browner and darker than the cap
        vec3 capTint = mix(vec3(0.66, 0.36, 0.24), vec3(0.86, 0.84, 0.82), smoothstep(5.0, 30.0, Age));
        vec3 dustTint = vec3(0.52, 0.41, 0.31);
        vec3 emberCol = heatColour(0.5);
        // fire keeps breathing through the smoke long after the fireball has gone dark
        float burn = 0.9 * exp(-Age / 7.0);
        float columnAge = 0.4 * exp(-Age / 6.0);

        float dtCur = dt;
        for (int i = 0; i < 48; i++) {
            if (trans < 0.02 || t > t1) break;
            vec3 p = t * rd - BlastRel;
            float head, collar;
            float s = shape(p, head, collar);
            float step = dtCur;
            if (s < -0.6) {
                // far outside the cloud: stride over the empty air (the shape is a rough distance in
                // units of the cloud's size, so a stride proportional to it cannot jump over much)
                step = dtCur * min(1.0 + (-0.6 - s) * 8.0, 8.0);
            } else if (s > -0.5) {
                // big round lobes make the outline (a cauliflower, not wisps); small ones roughen it
                vec3 q = TURN * (p * noiseScale) + flow;
                float lump = noise3(q);
                float lobe = 1.0 - abs(2.0 * lump - 1.0);
                float base = (s + (lobe - 0.45) * 0.55) * 3.4;
                float fray = detailed && base > -0.3 && base < 1.2 ? noise3(q * 2.9 + 7.3) : 0.5;
                // firm edges, a solid inside; smoke right at the lens is let through (from inside the
                // cloud the view reaches its structure instead of a smear stuck to the camera)
                float dens = smoothstep(0.0, 0.3, base + (fray - 0.5) * 0.45) * Cloud.y
                        * smoothstep(Scale * 0.05, Scale * 0.55, t);
                if (dens > 0.001) {
                    // self-shadow: how much cloud lies between this point and the sun
                    float h1, c1;
                    float l1 = shape(p + lightDir * Scale * 0.22, h1, c1);
                    float sunT = exp(-clamp(l1 * 3.0 + 0.6, 0.0, 1.0) * 2.6);
                    // the edges facing away from the sun stay dark too (light scatters forward)
                    float powder = 1.0 - exp(-dens * 3.0);
                    vec3 c = p - fireCentre;
                    float up = clamp(0.5 + 0.5 * normalize(c + vec3(0.0, Scale * 0.2, 0.0)).y, 0.0, 1.0);
                    float ground = exp(-max(p.y, 0.0) / (Scale * 0.15));
                    float r2 = dot(c, c) / max(Fireball.y * Fireball.y, 1.0);
                    float inHead = smoothstep(-0.4, 0.1, head);
                    vec3 albedo = mix(dustTint, capTint, inHead) * (1.0 - 0.15 * ground) * (0.8 + 0.35 * lobe);
                    vec3 light = skyFill * (0.35 + 0.65 * up) + sunLight * sunT * (0.4 + 0.6 * powder);
                    vec3 smoke = albedo * light;
                    // heat: the fireball's own fire, then fire showing in the cap's folds and underside,
                    // and the hot column feeding it
                    float fire = Fireball.z * exp(-r2 * 0.55) * (0.6 + 0.8 * lump) * inHead;
                    float folds = burn * inHead * smoothstep(0.5, 0.85, lump * 0.7 + fray * 0.3) * (1.0 - sunT * 0.7) * exp(-r2 * 0.6);
                    float under = burn * 0.5 * inHead * smoothstep(0.2, -0.7, c.y / max(Fireball.y, 1.0)) * exp(-r2 * 0.5);
                    float column = columnAge * smoothstep(0.0, 0.5, s) * (1.0 - inHead) * (0.5 + lump);
                    vec3 emit = emberCol * (folds * 1.6 + under + column);
                    if (fire > 0.01) emit += heatColour(min(fire, 1.0)) * fire * 1.4;
                    // the collar is white vapour, lit like a cloud
                    float vapour = smoothstep(-0.1, 0.3, collar - s + 0.1);
                    smoke = mix(smoke, vec3(0.95, 0.96, 0.99) * (0.3 * ambient + 0.8 * sunT * (0.2 + 0.8 * SkyLight)), vapour);
                    float a = 1.0 - exp(-sigma * dens * dtCur);
                    col += trans * a * (smoke + emit);
                    trans *= 1.0 - a;
                }
            }
            t += step;
            if (t > t1) break;
        }
        // the air between the viewer and a far cloud
        float haze = 1.0 - exp(-t0 / (Scale * 60.0));
        col = mix(col, vec3(0.55, 0.65, 0.8) * (1.0 - trans) * (0.2 + 0.8 * SkyLight), haze * 0.6);
    }

    if (shellA > 0.0) {
        col += trans * shellA * shellCol;
        trans *= 1.0 - shellA;
    }
    if (shellB > 0.0) {
        col += trans * shellB * shellCol;
        trans *= 1.0 - shellB;
    }
    fragColor = vec4(col, 1.0 - trans);
}
