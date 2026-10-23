#version 150
// The sky over the orbit throw's islands (OrbitTableFlip): the planet below, seen from the height of the
// arc, its air, a cloud deck passed on the way up and down, the stars once the air is gone, and the
// reentry fire. Units are planet radii; the camera is straight above the planet's centre.
uniform float Altitude; // the arc's height, 0 on the ground and 1 at the top
uniform float Space;    // 0 a blue sky, 1 black
uniform float Heat;     // the air burning on the way down
uniform float Clock;    // seconds since the throw
in vec3 dir;
out vec4 fragColor;

const vec3 SUN = vec3(0.5494, 0.3496, -0.7591);
const vec3 DAY_TOP = vec3(0.24, 0.45, 0.85);
const vec3 DAY_HORIZON = vec3(0.62, 0.76, 0.95);
const vec3 AIR = vec3(0.35, 0.62, 1.0);
const vec3 FIRE = vec3(1.0, 0.42, 0.08);
const float CLOUD_DECK = 0.004;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x),
                   mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
               mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x),
                   mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float a = 0.5, s = 0.0;
    for (int k = 0; k < 5; k++) {
        s += a * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return s;
}

void main() {
    vec3 d = normalize(dir);
    float h = 0.0015 + 0.42 * Altitude * Altitude;
    vec3 o = vec3(0.0, 1.0 + h, 0.0);

    // the sky: blue, giving way to black and stars as the air thins
    float up = max(d.y, 0.0);
    vec3 col = mix(DAY_HORIZON, DAY_TOP, pow(up, 0.6)) * (1.0 - Space);
    vec3 cell = floor(d * 220.0);
    col += vec3(step(0.9975, hash(cell)) * (0.6 + 0.4 * hash(cell + 3.0))) * Space;
    float sun = max(dot(d, SUN), 0.0);
    col += vec3(1.0, 0.95, 0.85) * (pow(sun, 2000.0) * 8.0 + pow(sun, 64.0) * 0.25 * (0.4 + 0.6 * Space));

    // the planet
    float b = dot(o, d);
    float c = dot(o, o) - 1.0;
    float disc = b * b - c;
    if (disc > 0.0 && -b - sqrt(disc) > 0.0) {
        vec3 n = normalize(o + d * (-b - sqrt(disc)));
        float spin = Clock * 0.002;
        vec3 q = vec3(n.x * cos(spin) - n.z * sin(spin), n.y, n.x * sin(spin) + n.z * cos(spin));
        // low down only a sliver of the planet shows: fields and woods at that scale, fading into continents
        float low = exp(-h * 25.0);
        float land = mix(fbm(q * 3.0), 0.5 + 0.35 * (fbm(q * min(0.9 / h, 600.0)) - 0.5) * 2.0, low);
        vec3 ground = land > 0.52
                ? mix(vec3(0.20, 0.36, 0.14), vec3(0.45, 0.38, 0.24), smoothstep(0.55, 0.7, land))
                : mix(vec3(0.02, 0.07, 0.22), vec3(0.05, 0.18, 0.38), smoothstep(0.3, 0.52, land));
        ground = mix(ground, vec3(0.95), smoothstep(0.5, 0.75, fbm(q * 6.0 + vec3(Clock * 0.004, 0.0, 0.0))) * 0.85);
        // a day side and a night side from orbit; all day under the island's own noon when still low
        float light = mix(clamp(dot(n, SUN) * 0.9 + 0.45, 0.08, 1.0), smoothstep(-0.2, 0.45, dot(n, SUN)) * 0.95 + 0.04, Space);
        // the air in front of the ground: thick at the limb, and everywhere when still low
        float haze = clamp(mix(pow(1.0 - clamp(dot(n, -d), 0.0, 1.0), 2.5), 0.45 + 0.4 * pow(1.0 - max(-d.y, 0.0), 3.0), low) * 0.85, 0.0, 1.0);
        col = mix(ground * light, mix(DAY_HORIZON, AIR, Space) * light, haze);
    } else if (b < 0.0) {
        // the thin blue rim of the air over the horizon
        float closest = sqrt(max(dot(o, o) - b * b, 0.0));
        col += AIR * exp(-max(closest - 1.0, 0.0) / 0.02) * Space;
    }

    // the cloud deck, passed through on the way up and again on the way down
    float toDeck = (CLOUD_DECK - h) / (abs(d.y) < 1e-4 ? 1e-4 : d.y);
    if (toDeck > 0.0) {
        vec2 at = d.xz * toDeck / CLOUD_DECK * 1.5;
        float cover = smoothstep(0.42, 0.68, fbm(vec3(at, Clock * 0.05)));
        float near = exp(-toDeck / (CLOUD_DECK * 6.0));
        col = mix(col, vec3(0.96, 0.97, 1.0) * (0.75 + 0.25 * up), cover * near);
    }
    // inside the deck itself: white mist streaming past
    float inDeck = exp(-abs(h - CLOUD_DECK) / 0.0012);
    col = mix(col, vec3(0.93, 0.95, 0.98), inDeck * smoothstep(0.3, 0.7, fbm(d * 5.0 + vec3(0.0, Clock * 1.5, 0.0))));

    // the reentry: the air ahead (below) compressed into a glowing cap, turbulent plasma tearing outward and
    // up past them, the sky above darkened by the glare
    float below = max(-d.y, 0.0);
    float plasma = fbm(d * 7.0 + vec3(0.0, Clock * 2.5, 0.0));
    float cap = smoothstep(0.15, 1.0, below);
    vec3 glow = mix(FIRE, vec3(1.0, 0.85, 0.55), cap * cap) * (0.55 + 0.9 * plasma);
    col *= 1.0 - 0.55 * Heat;
    col = mix(col, glow, Heat * clamp(cap * 0.95 + 0.25 * plasma * (1.0 - cap), 0.0, 1.0));
    // hot trails rising past the sides and overhead
    float trail = smoothstep(0.62, 0.9, noise(vec3(d.x * 18.0, d.y * 1.5 - Clock * 4.0, d.z * 18.0)));
    // streaks along the sides; straight overhead they would be seen end-on, as blotches
    col += FIRE * Heat * trail * (1.0 - cap) * pow(1.0 - up, 3.0) * 0.8;
    col += FIRE * Heat * 0.25 * pow(1.0 - abs(d.y), 4.0);

    fragColor = vec4(col, 1.0);
}
