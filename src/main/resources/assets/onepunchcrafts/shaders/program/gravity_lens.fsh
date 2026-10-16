#version 330 core

// Gravity Knuckle: a field so dense that space itself is squeezed. The picture behind it bends as
// through an unstable gravitational lens, light dims toward a black, ragged core, black lightning
// crawls over the field's surface with small white and violet flashes, and streaks fall inward.
// A post pass over the finished frame: it re-samples the scene, it does not paint on top of it.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;

uniform mat4 InvProjMat;
uniform vec2 OutSize;

// x, y: the well's centre on screen (uv); z: 1 when it is in front of the camera
uniform vec3 WellScreen;
// blocks from the camera to the well's centre, and the field's own radius in blocks
uniform vec2 WellDepth;
// on screen, in units of the screen's height: the field's reach and the core's (event horizon) radius
uniform vec2 WellRadii;
// x: strength 0..1 (grows in, collapses out); y: seconds; z: per-well seed; w: collapse flash 0..1
uniform vec4 WellState;

in vec2 texCoord;
out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float sum = 0.0, amp = 0.5;
    for (int i = 0; i < 4; i++) { sum += amp * noise(p); p = p * 2.03 + 17.1; amp *= 0.5; }
    return sum;
}

void main() {
    vec4 base = texture(DiffuseSampler, texCoord);
    float strength = clamp(WellState.x, 0.0, 1.0);
    float flash = clamp(WellState.w, 0.0, 1.0);
    if (WellScreen.z < 0.5 || strength + flash <= 0.001) { fragColor = base; return; }

    float aspect = OutSize.x / OutSize.y;
    vec2 d = (texCoord - WellScreen.xy) * vec2(aspect, 1.0);
    float r = length(d);
    float field = max(WellRadii.x, 1e-4);
    if (r > field * 1.4 + 0.02) { fragColor = base; return; }

    // whatever stands in front of the field is not bent by it
    float depth = texture(DepthSampler, texCoord).r;
    float sceneDist = 1e9;
    if (depth < 1.0) {
        vec4 h = InvProjMat * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
        sceneDist = length(h.xyz / h.w);
    }
    // (smoothstep needs its edges in order: GLSL leaves reversed edges undefined)
    float inFront = 1.0 - smoothstep(WellDepth.x - WellDepth.y * 0.9, WellDepth.x - WellDepth.y * 0.3, sceneDist);

    float t = WellState.y;
    float seed = WellState.z;

    // the heartbeat: a fast squeeze, a slow release, about 1.3 times a second
    float beat = exp(-fract(t * 1.3 + seed * 0.1) * 6.0);
    // and a low tremble: the lens never sits still
    vec2 tremble = (vec2(noise(vec2(t * 3.1, seed)), noise(vec2(seed, t * 2.7))) - 0.5) * WellRadii.y * 0.18 * strength;
    d -= tremble;
    r = length(d);
    float angle = atan(d.y, d.x);
    vec2 dir = r > 1e-6 ? d / r : vec2(0.0, 1.0);

    // the horizon: ragged, breathing, squeezed on each beat; never a clean disc
    float rag = fbm(vec2(angle * 2.2 + seed, t * 1.3)) - 0.5;
    float horizon = WellRadii.y * strength * (1.0 + 0.32 * rag + 0.05 * sin(t * 13.7) - 0.2 * beat);

    // the lens: a point mass bends light by its Einstein radius squared over the distance, faded out
    // at the field's edge, harder on each beat; the inner region also turns, as if space were wound in
    float einstein = horizon * 1.7 * (1.0 + 0.25 * beat);
    float reach = 1.0 - smoothstep(field * 0.45, field, r);
    float shift = einstein * einstein / max(r, horizon * 0.6) * reach;
    // waves of compression running inward through the field
    float waves = sin((r / field) * 18.0 + t * 9.0) * (1.0 - smoothstep(field * 0.25, field * 0.95, r))
            * smoothstep(horizon * 1.3, horizon * 2.5, r);
    shift += waves * field * 0.028 * strength;
    // the collapse: an inward snap, then one short wave of distortion racing out
    float waveR = field * 1.3 * (1.0 - flash);
    float shock = exp(-pow((r - waveR) / max(field * 0.06, 1e-4), 2.0)) * flash;
    shift -= shock * field * 0.06;
    float swirl = 1.1 * strength * (1.0 - smoothstep(horizon, field * 0.8, r));
    float s = sin(swirl), c = cos(swirl);
    vec2 turned = vec2(c * dir.x - s * dir.y, s * dir.x + c * dir.y);
    vec2 source = d - turned * shift;
    vec2 centre = WellScreen.xy + tremble / vec2(aspect, 1.0);
    // a slight split of colours near the ring: the image tears as space strains
    float split = 0.004 * strength * (1.0 - smoothstep(horizon, horizon * 3.0, r));
    vec2 uvR = centre + (source + turned * split) / vec2(aspect, 1.0);
    vec2 uvG = centre + source / vec2(aspect, 1.0);
    vec2 uvB = centre + (source - turned * split) / vec2(aspect, 1.0);
    vec3 col = vec3(texture(DiffuseSampler, clamp(uvR, 0.001, 0.999)).r,
                    texture(DiffuseSampler, clamp(uvG, 0.001, 0.999)).g,
                    texture(DiffuseSampler, clamp(uvB, 0.001, 0.999)).b);

    // light is swallowed toward the centre, deeper on each beat; the collapse darkens it all at once
    float swallow = 1.0 - smoothstep(horizon, horizon * 4.0, r);
    col *= 1.0 - (0.8 + 0.15 * beat) * swallow * strength;
    col *= 1.0 - 0.55 * flash * (1.0 - smoothstep(0.0, field, r));

    // the lens rim: thin, broken and dim, a strained edge rather than a glowing ring
    float ringR = horizon * 1.14;
    float ring = exp(-pow((r - ringR) / max(horizon * 0.05, 1e-4), 2.0));
    float broken = smoothstep(0.4, 0.75, noise(vec2(angle * 4.0 + seed, t * 3.0)));
    col += vec3(0.5, 0.36, 0.85) * ring * broken * (0.35 + 0.35 * beat) * strength;

    // how much detail the field can carry on screen: small and far, the strands would be fur
    float detail = smoothstep(0.03, 0.12, field);

    // black lightning crawling over the field's shell: ridges of a noise laid out along a spiral
    // around the core, jumping to a new shape a dozen times a second
    float shell = smoothstep(horizon * 1.1, horizon * 1.6, r) * (1.0 - smoothstep(field * 0.3, field * 0.65, r));
    float jump = floor(t * 12.0);
    float logR = log(max(r, 1e-4) / max(horizon, 1e-4));
    vec2 spiral = vec2((angle + logR * 1.3) * 1.1, logR * 3.5);
    // lightning is angular: the strand's path is snapped to short straight segments
    spiral = floor(spiral * 7.0) / 7.0 + (spiral - floor(spiral * 7.0) / 7.0) * 0.35;
    float warp = fbm(spiral * vec2(0.8, 1.2) + vec2(jump * 0.37 + seed, 0.0));
    float ridge = abs(fbm(spiral * vec2(0.6, 1.6) + vec2(warp * 1.5, jump * 0.61 + seed)) - 0.5);
    // thickness flickers frame to frame, some stretches heavier and darker
    float thick = 0.022 + 0.026 * hash(vec2(floor(spiral.x * 3.0), jump));
    float filament = (1.0 - smoothstep(0.0, thick, ridge)) * shell * mix(detail, 1.0, 0.35);
    col = mix(col, vec3(0.0), filament * 0.9 * strength);
    // short flashes riding the strands, at least as often violet as white, a frame or two each
    vec2 cell = floor(vec2(spiral.x * 6.0, spiral.y * 2.0) + jump * vec2(1.7, 0.3));
    float spark = step(0.94, hash(cell + seed)) * filament;
    // a true violet (a white heart inside it) or white
    vec3 sparkCol = hash(cell + 3.1) > 0.4 ? vec3(0.54, 0.17, 0.89) * 2.2 + vec3(0.25) : vec3(1.0);
    col += sparkCol * spark * 1.8 * strength;

    // streaks drawn in along the spiral: born at the edge, shortening and fading as they reach the rim
    float lane = smoothstep(0.72, 1.0, noise(vec2((angle + logR * 1.2 - t * 0.8) * 9.0 + seed, 0.0)));
    float fallIn = fract(r / field * 3.0 + t * 1.6);
    float near = smoothstep(horizon * 1.4, field * 0.7, r);
    float streak = lane * smoothstep(0.0, 0.15 + 0.2 * near, fallIn) * (1.0 - smoothstep(0.15 + 0.2 * near, 0.5, fallIn))
            * smoothstep(horizon * 1.4, horizon * 2.6, r) * (1.0 - smoothstep(field * 0.6, field, r));
    col += vec3(0.6, 0.55, 0.9) * streak * (0.4 + 0.5 * near) * strength * detail;

    // the core: no light at all
    float core = 1.0 - smoothstep(horizon * 0.88, horizon * 1.02, r);
    col = mix(col, vec3(0.0), core * strength);

    // the collapse wave's own faint edge
    col += vec3(0.7, 0.6, 1.0) * shock * 0.25;

    fragColor = vec4(mix(col, base.rgb, inFront), 1.0);
}
