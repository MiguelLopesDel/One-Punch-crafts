#version 330 core

// One source, four programs. The build (Gradle's generateAscensionShaders, and the preview's build.py)
// writes a copy of this file per scene with one of these defined, and the game runs only the program
// the frame needs: each keeps only the code its scene uses, so the GPU can run it wide (one program
// with every scene in it was too big for that, and every pixel paid for it). Without any of them
// defined, as here, it is all of them, the reference.
//   ASCENSION_WORLD     the land: Garou, the typhoon, the beam, the fall, the Sun and the Moon in his hand
//   ASCENSION_DISSOLVE  the hand-overs between the land and space: both, without the far universe
//   ASCENSION_SPACE     the Moon, the panels, the solar system and our galaxy
//   ASCENSION_UNIVERSE  space with the other galaxies and the lines of light between them
#if !defined(ASCENSION_WORLD) && !defined(ASCENSION_DISSOLVE) && !defined(ASCENSION_SPACE) && !defined(ASCENSION_UNIVERSE)
#define ASCENSION_WORLD
#define ASCENSION_DISSOLVE
#define ASCENSION_SPACE
#define ASCENSION_UNIVERSE
#endif
#if defined(ASCENSION_WORLD) || defined(ASCENSION_DISSOLVE)
#define DRAWS_WORLD
#endif
#if defined(ASCENSION_SPACE) || defined(ASCENSION_UNIVERSE) || defined(ASCENSION_DISSOLVE)
#define DRAWS_SPACE
#endif
#if defined(ASCENSION_UNIVERSE)
#define DRAWS_UNIVERSE
#endif

// Garou's cosmic ascension, drawn over the finished frame.
//
// Two stages share this pass.
//
// The world: the position of every pixel is rebuilt from the depth buffer (camera-relative, so
// floats stay precise), which lets a fullscreen pass put things *in* the world: the sky turned to
// space with the real Moon, the typhoon over Garou, the presence walking up to him, Garou's fall
// from the Moon, and the Sun and the Moon,
// small enough to hold, coming down into his hand. Terrain in front still hides them.
//
// Space (SpaceMix = 1): a separate camera in Earth radii. Earth from real maps, the Moon, the
// planets, our galaxy, and further out a universe of coloured galaxies that lines of light join
// one by one, faster and faster, until every one is linked.
//
// Then the ink pass: dark outlines over the colour, speed lines, and the impact flash with its
// inverted frame.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
// Minecraft binds at most 12 texture units per shader, so maps that share a layout share a file:
// R = city lights at night, G = clouds (both on Earth's map), B = the Moon's LOLA elevation,
// A = the Moon's colour (LROC), all equirectangular at 2048 x 1024.
uniform sampler2D EarthExtraSampler;
// 2 x 8 atlas: Mercury Venus / Mars Jupiter / Saturn Uranus / Neptune ring, then the Milky Way
// across rows 4-5 and Earth by day across rows 6-7
uniform sampler2D PlanetsSampler;
// Picture slots for God. The mod ships each as one transparent pixel; a resource pack may put
// pictures here (with transparency), each optionally with a depth map (white near, black far),
// and they are then drawn in place of the procedural shapes:
//   point: God rising on the Moon and pointing; walk: God walking up to Garou on the land.
uniform sampler2D GodPointSampler;
uniform sampler2D GodPointDepthSampler;
uniform sampler2D GodWalkSampler;
uniform sampler2D GodWalkDepthSampler;
// The chapter's panels of the Moon, stacked top to bottom (see "the chapter's panels").
uniform sampler2D MoonPanelsSampler;

uniform mat4 InvProjMat;
uniform mat4 InvViewMat;
uniform vec2 OutSize;

uniform vec3 HeadRel;     // Garou's head, relative to the camera
uniform vec3 MoonDir;     // unit direction to the Moon in Garou's sky
uniform vec3 Forward;     // Garou's horizontal facing
uniform vec2 Focus;       // screen uv the speed lines converge on

uniform float SkyDark;    // 0..1 sky to space, ground to night
uniform float Stars;      // 0..1 starfield
uniform float Align;      // 0..1 the seven stars sliding into their line (unused by this cut)
uniform float Ink;        // 0..1 the ink outlines over the colour
uniform float SpeedLines; // 0..1
uniform float Flash;      // 0..1 white
uniform float Invert;     // 0..1 negative impact frame
uniform float Seed;
uniform float iTime;

uniform float SpaceMix;   // how much of the picture is space: 0 the world, 1 space, between them a dissolve
uniform vec3 SpaceEye;
uniform vec3 SpaceTarget;
uniform float SpaceFov;   // vertical, degrees
uniform vec3 SpaceUp;     // the camera's up (the world's, except lifting off the planet)
uniform vec3 SpaceGod;
uniform float SpaceGodScale;
uniform vec3 SpaceMoon;
uniform float SpaceMoonRadius;
uniform float SpacePoint;     // 0..1 God's arm rising to point at Garou from the Moon
uniform float PanelMix;       // 0..1 the dissolve from the 3D Moon into the chapter's panel
uniform float PanelGrade;     // 0..1 the 3D Moon and sky taking on the first panel's colours
uniform float PanelLight;     // 1 while the space camera flies in on the Moon toward the panels: lit as in Garou's sky
uniform vec4 PanelRect;       // the panel on screen, in the stacked texture: u, v, width, height
uniform vec4 PanelCam;        // the 2D camera on it: centre x, y (fractions, y down), height, panel aspect
uniform vec4 PanelMoon;       // the graded panel's Moon: x, y (fractions), radius (of its width); its aspect
uniform vec4 PanelRect2;      // the panel dissolving in over it, and its own 2D camera
uniform vec4 PanelCam2;
uniform float PanelBlend;     // 0..1 how far that dissolve has gone
uniform vec4 PanelGradeRect;  // the panel whose colours the 3D Moon and sky take on
uniform float CloudVeil;      // 0..1 the bank of cloud the camera passes through between the world and space
uniform float VeilRise;       // 1 rising through it, -1 coming down
uniform vec3 StreakFrom;      // a streak of light across space: God's light down from the Moon, or Garou's fall
uniform vec3 StreakTo;
uniform float StreakHead;     // 0..1 how far along its head is
uniform float StreakGod;      // 1 God's light (white-blue), 0 Garou (violet)
uniform float StreakVisible;
uniform float MoonSky;        // 0..1 the deep blue sky behind the Moon while the presence comes out of it
uniform float SpaceUniverse;  // 0..1 the other galaxies appearing around ours
uniform float SpaceWeb;       // 0..1 the lines of light joining them, accelerating
uniform float SpaceGalaxy;    // 0..1 the drawn galaxy taking over from the Milky Way seen from inside
uniform vec3 SpaceSun;
uniform vec3 SpaceGalaxyCentre;
uniform float SpaceGalaxyRadius;

uniform float Typhoon;        // 0..1 the funnel coming down on Garou
uniform vec3 WalkFeetRel;     // God walking on the land: his feet, relative to the camera
uniform float WalkHeight;     // his height in blocks
uniform float WalkStride;     // steps taken (one unit per step pair)
uniform float WalkVisible;    // 0..1
uniform float ArrivalFlash;   // 0..1 the column of light he arrives in
uniform vec3 GiftSunRel;      // the little Sun coming down into Garou's hand, relative to the camera
uniform vec3 GiftMoonRel;     // the little Moon beside it
uniform float GiftRadius;     // their radius in blocks
uniform float GiftVisible;    // 0..1
uniform float GiftCrush;      // 0..1 his fist closing on them
uniform float Meteor;         // 0..1 Garou coming down from the Moon onto his spot

in vec2 texCoord;
out vec4 fragColor;

// Which picture slots a resource pack filled, and which of them came with depth (set in main).
bool pointImage;
bool walkImage;
bool pointDepth;
bool walkDepth;

#define PI 3.14159265
#define TAU 6.28318531
#define UP vec3(0.0, 1.0, 0.0)
#define SKY_DEPTH 0.99999

// Never pow(x, 2.0): pow is undefined for x < 0 and AMD drivers return NaN there.
float sqr(float x) { return x * x; }
float saturate(float x) { return clamp(x, 0.0, 1.0); }
float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float hash12(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec3 hash33(vec3 p) {
    return vec3(hash13(p), hash13(p + 17.3), hash13(p + 41.9));
}

float valueNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(mix(hash13(i), hash13(i + vec3(1, 0, 0)), f.x), mix(hash13(i + vec3(0, 1, 0)), hash13(i + vec3(1, 1, 0)), f.x), f.y);
    float b = mix(mix(hash13(i + vec3(0, 0, 1)), hash13(i + vec3(1, 0, 1)), f.x), mix(hash13(i + vec3(0, 1, 1)), hash13(i + vec3(1, 1, 1)), f.x), f.y);
    return mix(a, b, f.z);
}

float fbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * valueNoise(p);
        p *= 2.03;
        a *= 0.5;
    }
    return v;
}

// ---------------------------------------------------------------- reconstruction

vec3 viewPos(vec2 uv, float depth) {
    vec4 h = InvProjMat * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return (InvViewMat * vec4(h.xyz / h.w, 1.0)).xyz;
}

/** Tangent basis around a unit direction, for angular coordinates on the sky. */
void basis(vec3 d, out vec3 t1, out vec3 t2) {
    t1 = normalize(cross(d, abs(d.y) > 0.99 ? vec3(1.0, 0.0, 0.0) : UP));
    t2 = cross(t1, d);
}

/** Equirectangular lookup for a unit direction (u around the poles, v from the north pole). */
vec2 equirect(vec3 n) {
    return vec2(atan(n.z, n.x) / TAU + 0.5, acos(clamp(n.y, -1.0, 1.0)) / PI);
}

float raySphere(vec3 ro, vec3 rd, vec3 c, float r) {
    vec3 oc = ro - c;
    float b = dot(oc, rd);
    float h = b * b - dot(oc, oc) + r * r;
    if (h < 0.0) return -1.0;
    float t = -b - sqrt(h);
    return t > 0.0 ? t : -1.0;
}

/** Distance from a ray to a segment, and the ray parameter of the closest approach. */
float raySegment(vec3 rd, vec3 a, vec3 b, out float tRay) {
    vec3 ab = b - a;
    float abab = dot(ab, ab);
    float abrd = dot(ab, rd);
    float aoab = dot(-a, ab);
    float aord = dot(-a, rd);
    float denom = abab - abrd * abrd;
    // closest approach between the ray (origin, rd) and the segment: minimise |rd*t - a - ab*s|
    float s = denom > 1e-6 ? saturate((aoab - abrd * aord) / denom) : 0.0;
    vec3 onSeg = a + ab * s;
    tRay = max(dot(onSeg, rd), 0.0);
    return length(rd * tRay - onSeg);
}

// ---------------------------------------------------------------- shapes

/** Cellular noise: x = nearest feature, y = second nearest, z = id of the nearest cell. */
vec3 voronoi(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    float f1 = 8.0;
    float f2 = 8.0;
    float id = 0.0;
    for (int z = -1; z <= 1; z++)
    for (int y = -1; y <= 1; y++)
    for (int x = -1; x <= 1; x++) {
        vec3 g = vec3(float(x), float(y), float(z));
        // cells stretched along y: the long oval holes of the lattice
        vec3 o = hash33(i + g);
        vec3 d = (g + o - f) * vec3(1.0, 0.55, 1.0);
        float dist = length(d);
        if (dist < f1) {
            f2 = f1;
            f1 = dist;
            id = hash13(i + g + 7.7);
        } else if (dist < f2) {
            f2 = dist;
        }
    }
    return vec3(f1, f2, id);
}

// ---------------------------------------------------------------- picture slots

/**
 * True when a slot holds a real picture. The shipped slot is a single transparent pixel, so its
 * size says it all; sampling the picture would miss one whose figures sit away from the centre.
 */
bool hasPicture(sampler2D slot) {
    ivec2 size = textureSize(slot, 0);
    return size.x > 1 || size.y > 1;
}

/**
 * A picture standing in the scene as a card centred on `centre`, `height` tall (its width from
 * the picture's aspect), facing `normal`, its top toward `upHint`. With a depth map (white near,
 * black far) the card is raymarched as a relief — parallax occlusion mapping — so the picture
 * shifts with the camera like a 3D photo instead of sliding as a flat cut-out. The relief goes
 * `relief` times the height behind the card. Returns colour and coverage; `tMax` occludes it.
 */
vec4 photoCard(sampler2D image, sampler2D depthMap, bool hasDepth, vec3 ro, vec3 rd, vec3 centre,
               vec3 normal, vec3 upHint, float height, float relief, float tMax) {
    float dn = dot(rd, normal);
    if (dn >= -1e-3) return vec4(0.0);
    float t = dot(centre - ro, normal) / dn;
    if (t <= 0.0 || t > tMax) return vec4(0.0);
    vec3 right = normalize(cross(upHint, normal));
    vec3 up = cross(normal, right);
    vec2 size = vec2(textureSize(image, 0));
    float width = height * size.x / max(size.y, 1.0);
    vec3 hit = ro + rd * t - centre;
    vec2 uv = vec2(dot(hit, right) / width + 0.5, 0.5 - dot(hit, up) / height);
    if (hasDepth) {
        // march into the relief: each layer is a slice of depth behind the card
        const int LAYERS = 32;
        float layer = 1.0 / float(LAYERS);
        vec2 perDepth = vec2(dot(rd, right) / width, -dot(rd, up) / height) / -dn * (relief * height);
        vec2 p = uv;
        float depth = 0.0;
        float surface = 1.0 - texture(depthMap, p).r;
        float previousGap = surface;
        for (int i = 0; i < LAYERS; i++) {
            if (depth >= surface) break;
            previousGap = surface - depth;
            p += perDepth * layer;
            depth += layer;
            surface = 1.0 - texture(depthMap, p).r;
        }
        // settle between the last two layers so the relief has no steps
        float after = depth - surface;
        float w = saturate(after / max(after + previousGap, 1e-5));
        uv = mix(p, p - perDepth * layer, w);
    }
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return vec4(0.0);
    return texture(image, uv);
}

/** A card's facing: mostly its own direction, turned halfway to the camera so it is never edge-on. */
vec3 cardFacing(vec3 own, vec3 centre, vec3 ro) {
    return normalize(mix(own, normalize(ro - centre), 0.5));
}

/** A point of light at a camera-relative position: a sharp core a pixel or two wide and a soft halo. */
float pointGlow(vec3 rd, vec3 rel, float pix, float size) {
    float along = dot(rel, rd);
    if (along <= 0.0) return 0.0;
    float dpx = length(rd * along - rel) / (along * pix);
    return exp(-dpx / (1.1 * size)) * 1.6 + exp(-dpx / (5.0 * size)) * 0.3;
}

// ---------------------------------------------------------------- the presence
//
// What comes for Garou is never given a body here. Standing on the Moon or walking over the
// land it is a presence: a tall, soft column of light in the colours of his ascension, brighter
// at its heart, motes drifting up off it. A resource pack may put pictures in its place (the
// slots above).

/** The ascension's colours, low to high: blue, violet, magenta, pink. */
vec3 ascensionPalette(float x) {
    vec3 cool = mix(vec3(0.35, 0.45, 1.0), vec3(0.58, 0.3, 1.0), smoothstep(0.0, 0.4, x));
    vec3 warm = mix(vec3(0.95, 0.32, 0.85), vec3(1.0, 0.68, 0.88), smoothstep(0.7, 1.0, x));
    return mix(cool, warm, smoothstep(0.35, 0.75, x));
}

/**
 * The presence as a beam of light standing on `base`, `height` tall: straight and even, a white core
 * inside a blue-violet sheath, light running up it in long soft streaks, brightest at the ground and
 * fading into the sky at the top. It walks without swaying (`sway`, its stride, is not used for the
 * shape). Positions are relative to the ray origin `ro`; hidden beyond tMax. `point` (0..1) sends a
 * thread of light from it along `pointAt`. Colour and coverage.
 */
vec4 presenceLight(vec3 ro, vec3 rd, vec3 base, float height, float sway, float pix, float tMax,
                   float point, vec3 pointAt) {
    vec3 foot = base - ro;
    vec3 top = foot + vec3(0.0, height, 0.0);
    float tRay;
    float d = raySegment(rd, foot, top, tRay);
    if (tRay <= 0.0 || tRay > tMax) return vec4(0.0);
    float h = saturate((rd.y * tRay - foot.y) / height);
    float width = max(height * 0.045, tRay * pix * 1.5);
    float core = exp(-sqr(d / (width * 0.3)));
    float sheath = exp(-sqr(d / width) * 1.4);
    float halo = exp(-d / (width * 4.0)) * 0.22;
    // streaks running up the beam, long along it and soft across, so it never bulges
    float flow = 0.82 + 0.18 * valueNoise(vec3(d / width * 1.5, h * 6.0 - iTime * 1.5, 1.7));
    float fade = smoothstep(1.0, 0.72, h) * (0.85 + 0.15 * smoothstep(0.2, 0.0, h));
    vec3 tint = mix(vec3(0.45, 0.58, 1.0), vec3(0.72, 0.52, 1.0), h);
    vec3 col = (vec3(1.0) * core * 1.6 + tint * (sheath * flow * 1.1 + halo)) * fade;
    float coverage = saturate((core + sheath + halo) * fade);
    // pointing: a thread of light from high on the beam out toward whoever it means
    if (point > 0.001) {
        vec3 from = foot + vec3(0.0, height * 0.7, 0.0);
        float tp;
        float dp = raySegment(rd, from, from + pointAt * height * 0.55 * point, tp);
        float wp = max(width * 0.12, tp * pix);
        float thread = exp(-dp / wp) * 1.6 + exp(-dp / (wp * 6.0)) * 0.3;
        col += vec3(1.0, 0.9, 1.0) * thread * step(tp, tMax);
        coverage = max(coverage, saturate(thread));
    }
    return vec4(col, coverage);
}

// ---------------------------------------------------------------- Garou's sky

vec3 starfield(vec3 rd) {
    vec3 col = vec3(0.004, 0.006, 0.018);
    vec3 bandNormal = normalize(vec3(0.35, 0.25, -0.9));
    float band = exp(-sqr(dot(rd, bandNormal)) * 18.0);
    col += vec3(0.05, 0.04, 0.09) * band * (0.6 + 0.4 * hash13(floor(rd * 90.0)));
    for (int layer = 0; layer < 2; layer++) {
        float scale = layer == 0 ? 160.0 : 420.0;
        vec3 p = rd * scale;
        vec3 cell = floor(p);
        float h = hash13(cell + Seed * 17.0 + float(layer) * 7.0);
        if (h > (layer == 0 ? 0.975 : 0.955)) {
            vec3 centre = cell + 0.5 + (hash33(cell + 1.7) - 0.5) * 0.6;
            float d = length(p - centre);
            float twinkle = 0.7 + 0.3 * sin(iTime * (2.0 + h * 5.0) + h * 40.0);
            col += vec3(0.85, 0.9, 1.0) * exp(-sqr(d / 0.09)) * twinkle * (layer == 0 ? 1.4 : 0.8);
        }
    }
    return col;
}

/** Where star i ends up: a line falling from just under the Moon toward Garou's horizon. */
vec3 alignedStar(int i) {
    float k = float(i) / 6.0;
    float elevation = mix(radians(45.0), radians(13.0), k);
    vec3 target = Forward * cos(elevation) + UP * sin(elevation);
    vec3 offset = vec3(hash12(vec2(float(i), Seed)), hash12(vec2(Seed, float(i) * 3.7)),
                       hash12(vec2(float(i) * 1.9, 5.1))) - 0.5;
    vec3 start = normalize(target + offset * 0.9);
    float a = Align * Align * (3.0 - 2.0 * Align);
    return normalize(mix(start, target, a));
}

vec3 sevenStars(vec3 rd) {
    vec3 glow = vec3(0.0);
    vec3 previous = alignedStar(0);
    for (int i = 0; i < 7; i++) {
        vec3 dir = alignedStar(i);
        vec3 t1, t2;
        basis(dir, t1, t2);
        vec2 q = vec2(dot(rd, t1), dot(rd, t2));
        float facing = step(0.0, dot(rd, dir));
        float r = length(q);
        float core = exp(-sqr(r / 0.0035));
        float bloom = exp(-r / 0.014) * 0.35;
        float spike = (exp(-abs(q.x) / 0.0008) * exp(-abs(q.y) / (0.02 + 0.03 * Align))
                     + exp(-abs(q.y) / 0.0008) * exp(-abs(q.x) / (0.02 + 0.03 * Align)));
        glow += vec3(0.9, 0.93, 1.0) * (core * 3.0 + bloom + spike * 0.8) * facing;
        if (i > 0 && Align > 0.85) {
            vec3 ab = dir - previous;
            float h = saturate(dot(rd - previous, ab) / dot(ab, ab));
            float d = length(rd - (previous + ab * h));
            float pulse = 0.55 + 0.45 * sin(iTime * 7.0 - float(i) * 1.3 - h * 3.0);
            glow += vec3(0.8, 0.86, 1.0) * exp(-d / 0.0011) * saturate((Align - 0.85) / 0.15) * pulse * 0.9;
        }
        previous = dir;
    }
    return glow;
}

/**
 * The Moon's surface from the 4K map, in the map's own frame (m = unit normal, sun likewise).
 * Relief comes from the map's gradient, so the craters catch the light; where a pixel is finer
 * than a texel, procedural craters and grain take over so the close-up never turns to squares.
 */
vec3 moonSurface(vec3 m, vec3 sun, float footprint) {
    const vec2 TEXEL = vec2(1.0 / 2048.0, 1.0 / 1024.0);
    const float TEXEL_ANGLE = PI / 1024.0;
    vec2 uv = equirect(m);
    // Post-chain textures have no mipmaps: when a pixel spans several texels, average a pixel's
    // worth of the map ourselves, or the 4K map shimmers into noise at a distance.
    float spread = max(footprint / TEXEL_ANGLE, 1.0);
    vec2 tap = TEXEL * spread * 0.5;
    float h = texture(EarthExtraSampler, uv).a * 0.4;
    h += texture(EarthExtraSampler, uv + vec2(tap.x, tap.y)).a * 0.15;
    h += texture(EarthExtraSampler, uv + vec2(-tap.x, tap.y)).a * 0.15;
    h += texture(EarthExtraSampler, uv + vec2(tap.x, -tap.y)).a * 0.15;
    h += texture(EarthExtraSampler, uv + vec2(-tap.x, -tap.y)).a * 0.15;
    // relief from the measured elevation (LOLA), sloped over the same footprint and
    // exaggerated a few times so the craters read at this scale
    const float RELIEF = 0.0113 * 4.0;   // the map's height range in Moon radii, times four
    vec2 g = max(TEXEL * spread, vec2(1.0 / 2048.0, 1.0 / 1024.0));
    float he = texture(EarthExtraSampler, uv + vec2(g.x, 0.0)).b - texture(EarthExtraSampler, uv - vec2(g.x, 0.0)).b;
    float hs = texture(EarthExtraSampler, uv + vec2(0.0, g.y)).b - texture(EarthExtraSampler, uv - vec2(0.0, g.y)).b;
    vec3 east = normalize(cross(m, UP) + vec3(1e-5, 0.0, 0.0));
    vec3 south = cross(m, east);
    float slopeE = he * RELIEF / (2.0 * TAU * g.x);
    float slopeS = hs * RELIEF / (2.0 * PI * g.y);
    vec3 n = normalize(m - east * slopeE - south * slopeS);
    // below a texel: small craters and regolith grain, faded in with the zoom
    float detail = smoothstep(TEXEL_ANGLE, TEXEL_ANGLE * 0.25, footprint);
    if (detail > 0.0) {
        vec3 v = voronoi(m * 700.0);
        float rim = exp(-abs(v.x - 0.32) / 0.035) * step(0.55, v.z);
        float bowl = (1.0 - smoothstep(0.0, 0.3, v.x)) * step(0.55, v.z);
        float grain = fbm(m * 2600.0);
        h *= 1.0 + detail * (0.12 * rim - 0.1 * bowl + 0.15 * (grain - 0.5));
        n = normalize(n + detail * south * (rim - bowl) * 0.1);
    }
    float light = saturate(dot(n, sun));
    return vec3(1.0, 0.98, 0.94) * h * 1.3 * (0.03 + 0.97 * light);
}

/** The real Moon, large in Garou's sky. */
/**
 * The Moon's light in its own map frame (x toward the viewer, y north, z to the viewer's left) when
 * seen from Earth: from the front, a little up and to the left. Garou's sky draws it so, and the
 * space camera keeps it while it flies in, so the hand-over between them does not show.
 */
const vec3 SKY_MOON_LIGHT = vec3(0.88, 0.3, 0.35) / 0.99343;

/**
 * A world direction in the Moon's map frame. The Moon keeps its near side to Earth: that face looks
 * back along the level line from Earth to it, north up.
 */
vec3 toLunar(vec3 v) {
    vec3 ahead = normalize(vec3(SpaceMoon.x, 0.0, SpaceMoon.z));
    vec3 right = normalize(cross(ahead, UP));
    return vec3(dot(v, -ahead), dot(v, UP), -dot(v, right));
}

vec4 skyMoon(vec3 rd, float pix) {
    // GarouAscensionScript.SKY_MOON_RADIUS: the space Moon's size from where the camera takes over
    const float R = 0.0241;
    // the disc's axes along the screen's (he looks straight at it, level): the same face and light
    // the space camera picks up when it takes over (toLunar, SKY_MOON_LIGHT)
    vec3 t1 = normalize(cross(MoonDir, UP));
    vec3 t2 = cross(t1, MoonDir);
    vec2 q = vec2(dot(rd, t1), dot(rd, t2)) / R;
    float r2 = dot(q, q);
    float facing = step(0.0, dot(rd, MoonDir));
    float corona = exp(-max(sqrt(r2) - 1.0, 0.0) * R / 0.02) * 0.22 * facing;
    if (r2 >= 1.0 || facing < 0.5) return vec4(vec3(0.75, 0.8, 1.0) * corona, 0.0);
    vec3 n = vec3(q, sqrt(1.0 - r2));
    // the near side of the real map faces us: longitude 0 at the disc's centre
    vec3 lunar = normalize(vec3(n.z, n.y, -n.x));
    return vec4(moonSurface(lunar, SKY_MOON_LIGHT, pix / R), 1.0);
}

// ---------------------------------------------------------------- the Sun and the Moon in his hand

/**
 * The Sun and the Moon, a hand's width across, coming down into Garou's open hand; GiftCrush
 * closes his fist on them, and they go out in a burst of light. Returns the surfaces (colour and
 * coverage); `light` gets their glow, added over everything.
 */
vec4 drawGifts(vec3 rd, float sceneT, float pix, out vec3 light) {
    light = vec3(0.0);
    if (GiftVisible <= 0.001) return vec4(0.0);
    float shrink = 1.0 - smoothstep(0.0, 0.6, GiftCrush);
    float r = GiftRadius * shrink;
    vec4 surface = vec4(0.0);
    float tBest = sceneT;
    if (r > 1e-4) {
        float ts = raySphere(vec3(0.0), rd, GiftSunRel, r);
        if (ts > 0.0 && ts < tBest) {
            tBest = ts;
            vec3 n = normalize(rd * ts - GiftSunRel);
            float limb = saturate(dot(n, -rd));
            // two octaves: at the size it is held, more would not show
            vec3 q = n * 9.0 + vec3(0.0, iTime * 0.4, 0.0);
            float boil = valueNoise(q) * 0.65 + valueNoise(q * 2.03 + 3.7) * 0.35;
            vec3 c = mix(vec3(1.0, 0.45, 0.12), vec3(1.0, 0.92, 0.6), boil) * (0.55 + 0.75 * limb) * 1.6;
            surface = vec4(c, 1.0);
        }
        float tm = raySphere(vec3(0.0), rd, GiftMoonRel, r);
        if (tm > 0.0 && tm < tBest) {
            tBest = tm;
            vec3 n = normalize(rd * tm - GiftMoonRel);
            // (the map's own detail is all that shows at this size: no procedural craters under it)
            vec3 c = moonSurface(n, normalize(GiftSunRel - GiftMoonRel), max(pix * tm / r, PI / 1024.0));
            surface = vec4(c, 1.0);
        }
        // the Sun's corona, and its light
        float along = dot(GiftSunRel, rd);
        if (along > 0.0 && along < sceneT + r) {
            float d = length(rd * along - GiftSunRel);
            light += vec3(1.0, 0.7, 0.35) * (exp(-max(d - r, 0.0) / (r * 0.5)) * 0.9 + exp(-d / (r * 4.0)) * 0.25) * shrink;
        }
    }
    // the crush: a burst of their light out between his fingers, sparks flying
    if (GiftCrush > 0.001) {
        vec3 centre = mix(GiftSunRel, GiftMoonRel, 0.5);
        float burst = sin(PI * saturate(GiftCrush * 1.3)) ;
        light += ascensionPalette(0.8) * pointGlow(rd, centre, pix, 2.0 + GiftCrush * 30.0) * burst * 2.0;
        for (int i = 0; i < 12; i++) {
            vec3 dir = normalize(hash33(vec3(float(i), 1.3, 7.7)) - 0.5);
            vec3 spark = centre + dir * GiftCrush * (0.8 + hash12(vec2(float(i), 2.0)) * 1.4);
            if (dot(spark, rd) < sceneT) light += mix(vec3(1.0, 0.75, 0.4), vec3(0.8, 0.7, 1.0), float(i % 2))
                                                * pointGlow(rd, spark, pix, 1.0) * (1.0 - GiftCrush);
        }
    }
    light *= GiftVisible;
    return vec4(surface.rgb, surface.a * GiftVisible);
}

/** A column of light between two camera-relative points, `radius` blocks wide, hidden behind terrain. */
vec3 columnOfLight(vec3 rd, float sceneT, float pix, vec3 base, vec3 top, float radius, float strength) {
    if (strength <= 0.001) return vec3(0.0);
    float tRay;
    float d = raySegment(rd, base, top, tRay);
    if (tRay > sceneT) return vec3(0.0);
    float w = max(radius, tRay * pix);
    float core = exp(-sqr(d / (w * 0.35)));
    float glow = exp(-d / (w * 2.5)) * 0.5 + exp(-d / (w * 12.0)) * 0.15;
    float flicker = 0.85 + 0.15 * sin(iTime * 37.0) * sin(iTime * 23.0 + 1.1);
    return vec3(1.0, 0.98, 0.94) * (core * 2.5 + glow) * strength * flicker;
}

/**
 * The typhoon: a funnel of wind standing on Garou, narrow at the ground and opening up to the
 * clouds, its walls of torn cloud wheeling round him. While Typhoon rises the funnel's foot
 * comes down out of the sky; from where he lies he looks up its throat at the Moon.
 *
 * The walls are a surface of revolution: the ray's crossings of it are found with cheap steps (no
 * noise), refined, and only there, at most twice per pixel, is the cloud's swirl worked out. Colour
 * and coverage.
 */
float typhoonRadius(float h) { return mix(5.0, 85.0, pow(saturate(h / 150.0), 1.7)); }

vec4 typhoonWall(vec3 p, float foot) {
    float h = p.y;
    if (h < foot || h > 150.0) return vec4(0.0);
    float a = atan(p.z, p.x);
    float rho = length(p.xz);
    // two octaves of noise are enough at the size the walls are seen
    vec3 q = vec3(a * 2.2 + h * 0.035 - iTime * 1.6, h * 0.025, rho * 0.03);
    float swirl = valueNoise(q) * 0.65 + valueNoise(q * 2.03 + 7.1) * 0.35;
    float alpha = smoothstep(0.38, 0.75, swirl) * smoothstep(foot, foot + 12.0, h) * smoothstep(150.0, 135.0, h) * 0.6;
    return vec4(mix(vec3(0.38, 0.34, 0.46), vec3(0.8, 0.76, 0.9), saturate(swirl)), alpha);
}

vec4 typhoonFunnel(vec3 rd, float sceneT) {
    if (Typhoon <= 0.001) return vec4(0.0);
    vec3 axis = HeadRel - vec3(0.0, 0.3, 0.0);
    float foot = 150.0 * (1.0 - Typhoon);          // the funnel's bottom, above the ground
    float tMax = min(sceneT, 900.0);
    vec4 acc = vec4(0.0);
    float t = 0.3;
    vec3 p = rd * t - axis;
    float f = length(p.xz) - typhoonRadius(p.y);
    int hits = 0;
    for (int i = 0; i < 28; i++) {
        float tn = min(t * 1.28 + 0.6, tMax);
        vec3 pn = rd * tn - axis;
        float fn = length(pn.xz) - typhoonRadius(pn.y);
        if (sign(fn) != sign(f)) {
            // the crossing, between the two samples
            float tc = mix(t, tn, f / (f - fn));
            vec4 wall = typhoonWall(rd * tc - axis, foot);
            acc.rgb += (1.0 - acc.a) * wall.rgb * wall.a;
            acc.a += (1.0 - acc.a) * wall.a;
            if (++hits == 2) break;
        }
        t = tn;
        f = fn;
        if (t >= tMax) break;
    }
    // dust thrown up where the foot touches the ground: where the ray meets the ground ring
    if (Typhoon > 0.9 && rd.y < -0.01) {
        float tg = -axis.y / rd.y;
        if (tg > 0.0 && tg < sceneT + 2.0) {
            vec3 g = rd * tg - axis;
            float rho = length(g.xz);
            float ring = exp(-abs(rho - 9.0) / 5.0);
            if (ring > 0.05) {
                float dust = saturate(valueNoise(vec3(atan(g.z, g.x) * 3.0 - iTime * 2.5, rho * 0.2, 0.0)) * 1.6 - 0.3)
                           * ring * 0.4 * smoothstep(0.9, 1.0, Typhoon);
                acc.rgb += (1.0 - acc.a) * vec3(0.55, 0.5, 0.58) * dust;
                acc.a += (1.0 - acc.a) * dust;
            }
        }
    }
    return vec4(acc.rgb, saturate(acc.a) * Typhoon);
}

/**
 * The presence walking up to Garou across the land: the beam of light, moving with its
 * stride. Or the supplied picture, bobbing with the steps. Colour and coverage; terrain in
 * front hides it.
 */
vec4 walkingPresence(vec3 rd, float sceneT, float pix) {
    if (WalkVisible <= 0.001 || WalkHeight <= 0.0) return vec4(0.0);
    float s = WalkHeight;
    vec3 toGarou = HeadRel - WalkFeetRel;
    vec3 fwd = normalize(vec3(toGarou.x, 0.0, toGarou.z) + vec3(1e-4, 0.0, 0.0));
    vec3 centre = WalkFeetRel + UP * s * 0.5;
    if (walkImage) {
        vec3 bob = UP * s * 0.012 * sin(WalkStride * TAU * 2.0);
        vec4 card = photoCard(GodWalkSampler, GodWalkDepthSampler, walkDepth, vec3(0.0), rd, centre + bob,
                              cardFacing(fwd, centre, vec3(0.0)), UP, s, 0.15, sceneT);
        return vec4(card.rgb, card.a * WalkVisible);
    }
    vec4 col = presenceLight(vec3(0.0), rd, WalkFeetRel, s, WalkStride, pix, sceneT, 0.0, fwd);
    col.a *= WalkVisible;
    return col;
}

/**
 * Garou coming down from the Moon: a white-violet head of fire with a long trail, falling out
 * of the Moon's direction onto his spot. Additive light.
 */
vec3 meteorStreak(vec3 rd, float sceneT, float pix) {
    if (Meteor <= 0.001) return vec3(0.0);
    vec3 sky = HeadRel + MoonDir * 420.0;
    float fall = Meteor * Meteor;
    vec3 head = mix(sky, HeadRel, fall);
    vec3 tail = mix(sky, head, 0.55);
    float tRay;
    float d = raySegment(rd, tail, head, tRay);
    if (tRay > sceneT) return vec3(0.0);
    float w = max(1.2, tRay * pix);
    float along = saturate(length(rd * tRay - tail) / max(length(head - tail), 1e-3));
    float trail = (exp(-d / (w * 0.6)) * 1.6 + exp(-d / (w * 5.0)) * 0.4) * along * along;
    float tHead;
    float dh = raySegment(rd, head, head, tHead);
    float core = exp(-dh / max(2.5, tHead * pix * 2.0)) * 3.0;
    vec3 palette = mix(vec3(0.62, 0.35, 1.0), vec3(1.0, 0.75, 0.95), along);
    return palette * trail + vec3(1.0, 0.95, 1.0) * core * step(tHead, sceneT);
}

// ---------------------------------------------------------------- space


/** The point over Garou in space: on the Earth-Moon line, `height` Earth radii from the centre. */
vec3 SpaceGarou(float height) { return normalize(SpaceMoon) * height; }

/** The Milky Way panorama seen from inside it, from rows 4-5 of the atlas. */
vec3 milkyWay(vec3 rd) {
    vec2 uv = equirect(rd);
    return texture(PlanetsSampler, vec2(fract(uv.x), (4.0 + 2.0 * clamp(uv.y, 0.002, 0.998)) / 8.0)).rgb;
}

vec3 planetAtlas(int index, vec3 n) {
    vec2 uv = equirect(n);
    vec2 cell = vec2(float(index % 2), float(index / 2));
    return texture(PlanetsSampler, (cell + vec2(fract(uv.x), clamp(uv.y, 0.002, 0.998))) / vec2(2.0, 8.0)).rgb;
}

/**
 * The planets on their orbits round the Sun, in Earth radii: Mercury, Venus, Mars, Jupiter,
 * Saturn, Uranus, Neptune. Orbits are the real ones compressed (AU^0.6, Earth at 2400) so the
 * whole system fits between Earth and the galaxy; radii are the real ones times three.
 * Centre in xyz, radius in w.
 */
vec4 planetAt(int i) {
    float orbit[7] = float[7](1359.0, 1976.0, 3092.0, 6454.0, 9313.0, 14136.0, 18504.0);
    // GarouAscensionScript.PLANET_ORBIT, PLANET_PHASE, PLANET_RADIUS: the flight out passes them
    float phase[7] = float[7](2.1, -1.2, 0.3, -0.22, 0.17, -0.12, 0.09);
    float radius[7] = float[7](1.2, 2.9, 1.6, 34.0, 28.0, 12.0, 11.5);
    vec3 e1 = normalize(-SpaceSun);
    vec3 e2 = normalize(cross(UP, e1));
    return vec4(SpaceSun + (e1 * cos(phase[i]) + e2 * sin(phase[i])) * orbit[i], radius[i]);
}

/** Each planet's colour when it is only a point of light. */
vec3 planetTint(int i) {
    vec3 tint[7] = vec3[7](vec3(0.75, 0.72, 0.7), vec3(1.0, 0.92, 0.75), vec3(1.0, 0.55, 0.35),
                           vec3(0.95, 0.85, 0.7), vec3(1.0, 0.88, 0.6), vec3(0.6, 0.9, 1.0), vec3(0.4, 0.55, 1.0));
    return tint[i];
}



/**
 * The galaxy seen from outside: a disc of two spiral arms in the colours of Garou's cosmic
 * form — violet and magenta arms, a blue rim, a white-pink core — with dark dust lanes and
 * stars. Additive light from its plane and its bulge.
 */
vec3 galaxyDisc(vec3 ro, vec3 rd, float pix) {
    vec3 normal = normalize(vec3(0.25, 1.0, 0.15));
    vec3 gx = normalize(cross(normal, vec3(0.0, 0.0, 1.0)));
    vec3 gy = cross(normal, gx);
    vec3 rel = SpaceGalaxyCentre - ro;
    vec3 col = vec3(0.0);
    float denom = dot(rd, normal);
    if (abs(denom) > 1e-4) {
        float t = dot(rel, normal) / denom;
        if (t > 0.0) {
            vec3 p = rd * t - rel;
            vec2 q = vec2(dot(p, gx), dot(p, gy)) / SpaceGalaxyRadius;
            float r = length(q);
            float a = atan(q.y, q.x);
            float spiral = a - 3.4 * log(r + 0.03);
            float arm = 0.5 + 0.5 * cos(2.0 * spiral);
            arm = arm * arm * arm * arm;
            float mottle = fbm(vec3(q * 24.0, 0.0));
            float lane = 1.0 - 0.6 * smoothstep(0.55, 0.85, 0.5 + 0.5 * cos(2.0 * spiral + 0.5)) * smoothstep(0.08, 0.3, r);
            float density = exp(-r * 3.0) * (0.25 + 1.4 * arm) * (0.6 + 0.8 * mottle) * lane * smoothstep(1.05, 0.55, r);
            vec3 armColour = mix(mix(vec3(0.95, 0.35, 0.85), vec3(0.55, 0.28, 1.0), smoothstep(0.1, 0.5, r)),
                                 vec3(0.35, 0.45, 1.0), smoothstep(0.5, 0.95, r));
            col += armColour * density * 1.2;
            // stars of the disc, each a point a pixel or two wide however close the camera is
            vec2 cell = floor(q * 220.0);
            float h = hash12(cell);
            float fromStar = length(fract(q * 220.0) - 0.5) / 220.0 * SpaceGalaxyRadius;
            float px = fromStar / max(t * pix, 1e-6);
            col += vec3(1.0, 0.9, 1.0) * step(0.985, h) * exp(-px / 1.2) * exp(-r * 2.0) * 1.5;
        }
    }
    // the bulge, glowing whatever the angle
    float along = max(dot(rel, rd), 0.0);
    float dc = length(rd * along - rel) / SpaceGalaxyRadius;
    // from out among the other galaxies ours is one of them, not a blinding star
    col += vec3(1.0, 0.86, 0.95) * (exp(-dc / 0.04) * 1.6 + exp(-dc / 0.15) * 0.35) * (1.0 - 0.75 * SpaceUniverse);
    return col;
}

// ---------------------------------------------------------------- the universe of galaxies
//
// Out past ours, the other galaxies lie on one sheet through it, facing the way the camera pulls
// out. How many there are anywhere comes from the cosmic web: a tileable map of filaments, knots
// and voids (the alpha of the atlas rows 4-7), read at three scales (superclusters, the clusters
// along them, the groups inside those), each faded out once its detail is finer than a pixel.
// Galaxies sit one per cell of a grid. Seen from too far to tell apart, coarser grids of brighter
// galaxies take over, and the light of the rest becomes a glow along the web. The lines of light
// join the galaxies of a coarse grid, cell to neighbouring cell, spreading out from ours.

const float GALAXY_CELL = 6.0e5;     // Earth radii between neighbouring galaxies: close enough that a
                                     // ring of them is in frame while our own still fills much of it
const float WEB_TILE_3 = 7.0e9;      // the web map's tile at the scale of superclusters
const float WEB_TILE_2 = 7.0e8;      // ... of clusters
const float WEB_TILE_1 = 7.0e7;      // ... of groups
const float LINK_CELL = 1.5e8;       // the grid of galaxies the lines join: thousands of them in frame
const float WEB_REACH = 80.0;        // GarouAscensionScript.WEB_REACH, in link cells

vec3 universeNormal() { return normalize(vec3(0.25, 1.0, 0.15)); }

mat2 rot2(float a) {
    float c = cos(a);
    float s = sin(a);
    return mat2(c, -s, s, c);
}

/**
 * The colours of Garou's cosmic body, around a loop: deep blue, violet, magenta, rose, pale
 * lavender, cyan, back to blue. Any x picks a colour on it, so every line can have its own.
 */
vec3 cosmicColour(float x) {
    const vec3 STOPS[6] = vec3[6](vec3(0.16, 0.24, 0.95), vec3(0.45, 0.24, 0.95), vec3(0.88, 0.26, 0.78),
                                 vec3(1.0, 0.52, 0.78), vec3(0.86, 0.8, 1.0), vec3(0.36, 0.78, 1.0));
    float f = fract(x) * 6.0;
    int i = int(f);
    return mix(STOPS[i], STOPS[(i + 1) % 6], smoothstep(0.0, 1.0, fract(f)));
}

float webMap(vec2 x) {
    vec2 f = fract(x);
    return texture(PlanetsSampler, vec2(f.x, 0.5 + 0.5 * clamp(f.y, 0.002, 0.998))).a;
}

/**
 * How crowded with galaxies the sheet is at u (0..1), seen with pixels `w` wide. Each scale is
 * turned about our galaxy, which sits on a knot of the map at every scale. `coarse` reads only
 * the two largest scales.
 */
float cosmicDensity(vec2 u, float w, bool coarse) {
    float rho = webMap(u / WEB_TILE_3);
    float f2 = saturate(WEB_TILE_2 / 1024.0 / w - 0.5);
    if (f2 > 0.0) rho *= mix(1.0, 0.25 + 1.5 * webMap(rot2(1.1) * u / WEB_TILE_2), f2);
    if (!coarse) {
        float f1 = saturate(WEB_TILE_1 / 1024.0 / w - 0.5);
        if (f1 > 0.0) rho *= mix(1.0, 0.35 + 1.3 * webMap(rot2(2.3) * u / WEB_TILE_1), f1);
    }
    return saturate(rho);
}

/** The colours of the deep-field pictures: young blue spirals, old gold ellipticals, pink starbursts. */
vec3 galaxyTint(float h) {
    if (h < 0.3) return vec3(0.45, 0.62, 1.0);
    if (h < 0.5) return vec3(1.0, 0.78, 0.45);
    if (h < 0.65) return vec3(1.0, 0.45, 0.75);
    if (h < 0.78) return vec3(0.95, 0.93, 1.0);
    if (h < 0.9) return vec3(0.4, 0.92, 0.95);
    return vec3(1.0, 0.55, 0.35);
}

/**
 * One galaxy on the sheet, `d` from its centre: a spiral, an elliptical or an irregular cloud,
 * tilted at random; a point of its colour once it is too small to show a shape. Additive light.
 */
vec3 sheetGalaxy(vec2 d, float radius, vec3 h, vec3 tint, float w, float bright) {
    float px = radius / w;
    if (px < 2.5) {
        float dp = length(d) / w;
        return tint * (exp(-dp / 0.9) * 1.2 + exp(-dp / 3.5) * 0.1) * bright * min(0.35 + px * 0.4, 1.2);
    }
    if (length(d) > radius * 1.6) return vec3(0.0);
    vec2 q = rot2(h.z * TAU) * d / radius;
    q.y /= 0.3 + 0.7 * h.y;
    float r = length(q);
    vec3 col;
    if (h.x < 0.55) {
        float arms = h.y > 0.6 ? 3.0 : 2.0;
        float spiral = atan(q.y, q.x) - (2.6 + 2.2 * h.z) * log(r + 0.04);
        float arm = pow(0.5 + 0.5 * cos(arms * spiral), 3.0);
        float density = exp(-r * 3.2) * (0.25 + 1.6 * arm) * smoothstep(1.0, 0.45, r);
        col = mix(vec3(1.0, 0.85, 0.6), tint, smoothstep(0.05, 0.35, r)) * density * 1.3;
        vec2 kc = floor(q * 22.0);
        float knot = step(0.9, hash12(kc + h.z * 50.0)) * arm * smoothstep(1.0, 0.3, r);
        col += vec3(1.0, 0.35, 0.7) * knot * exp(-length(fract(q * 22.0) - 0.5) * 6.0) * 1.2;
    } else if (h.x < 0.8) {
        col = tint * (exp(-r * 5.0) * 1.6 + exp(-r * 1.8) * 0.25);
    } else {
        float cloud = smoothstep(0.35, 0.8, valueNoise(vec3(q * 2.6, h.z * 30.0)));
        col = mix(tint, vec3(1.0, 0.4, 0.8), cloud) * cloud * exp(-r * 1.6) * smoothstep(1.1, 0.4, r) * 1.4;
    }
    col += vec3(1.0, 0.9, 0.7) * exp(-sqr(r / 0.06)) * 1.2;
    return col * bright;
}

/**
 * The link grid's galaxy in cell c, and whether there is one; ours is at the corner of cell 0.
 * `density` is the web's density here (read once per pixel, not per galaxy: neighbours share it).
 */
vec2 linkNode(ivec2 c, float density, out bool on) {
    if (c == ivec2(0)) {
        on = true;
        return vec2(0.0);
    }
    vec3 h = hash33(vec3(vec2(c), 41.0));
    vec2 node = (vec2(c) + 0.15 + 0.7 * h.xy) * LINK_CELL;
    // everywhere, thickest along the web: the voids thin out but are never empty
    on = h.z < 0.5 + density * 2.5;
    return node;
}

vec3 hueColour(float h) {
    return clamp(abs(fract(h + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}

/**
 * A colour from OKLCH (perceptual lightness, chroma, hue in turns), as display sRGB. Picking L, C
 * and h at random spreads colours evenly over everything a screen can show: teal, salmon, olive,
 * lavender, coral, mint, ochre, wine... not just the six corners of the RGB wheel.
 */
vec3 oklch(float lightness, float chroma, float hue) {
    float a = chroma * cos(hue * TAU);
    float b = chroma * sin(hue * TAU);
    float l = lightness + 0.3963377774 * a + 0.2158037573 * b;
    float m = lightness - 0.1055613458 * a - 0.0638541728 * b;
    float s = lightness - 0.0894841775 * a - 1.2914855480 * b;
    l = l * l * l;
    m = m * m * m;
    s = s * s * s;
    vec3 linear = vec3(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
                       -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
                       -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
    return pow(clamp(linear, 0.0, 1.0), vec3(1.0 / 2.2));
}

/** A random colour of its own for a seed: any hue, from pale to deep, from greyish to vivid. */
vec3 randomColour(vec2 seed) {
    vec3 h = hash33(vec3(seed, 12.7));
    return oklch(0.5 + 0.45 * h.x, 0.04 + 0.26 * h.y * h.y, h.z);
}

/**
 * A line's own colour at `along` (0..1 down it), from its seed: most lines run from one colour of
 * their own into another; some burn white-hot, some are dashed in two colours, some run through
 * the whole wheel; each with its own brightness.
 */
vec3 lineColour(vec2 seed, float along) {
    vec3 h = hash33(vec3(seed, 8.8));
    vec3 a = randomColour(seed);
    vec3 b = randomColour(seed + 31.7);
    vec3 colour;
    if (h.x < 0.05) colour = vec3(1.0, 0.96, 0.9) * 1.25;                                   // white-hot
    else if (h.x < 0.13) colour = mix(a, b, step(0.5, fract(along * 7.0)));                // dashed
    else if (h.x < 0.19) colour = oklch(0.75, 0.18, fract(h.y + along * 1.5));             // a rainbow
    else colour = mix(a, b, smoothstep(0.0, 1.0, along));
    return colour * (0.65 + 0.6 * h.z);
}

/** Distance from p to the segment ab; `along` is where on it (0 at a, 1 at b) the nearest point is. */
float segmentDistance(vec2 p, vec2 a, vec2 b, out float along) {
    vec2 ab = b - a;
    along = saturate(dot(p - a, ab) / max(dot(ab, ab), 1e-6));
    return length(p - a - ab * along);
}

/**
 * The lines of light, each its own colour, spreading out from our galaxy along the link grid
 * faster and faster: an edge starts growing from its nearer end when the front reaches it.
 */
vec3 linkWeb(vec2 u, float w) {
    float reach = pow(SpaceWeb, 2.2) * WEB_REACH;
    float done = smoothstep(0.96, 1.0, SpaceWeb);
    float pulse = 1.0 + done * (0.5 + 0.4 * sin(iTime * 7.0));
    vec2 cellPos = u / LINK_CELL;
    ivec2 pc = ivec2(floor(cellPos));
    float density = cosmicDensity(u, w, true);
    // Every galaxy sits at least 0.15 of a cell in from its cell's edges, so a line drawn no further
    // than that from its centre line can only reach this pixel from the four cells round the corner of
    // the cell it is nearest: 16 lines to look at, not the 36 of the whole neighbourhood.
    float cellPx = LINK_CELL / w;
    float lineReach = min(9.0, 0.14 * cellPx);
    ivec2 corner = pc + ivec2(step(0.5, fract(cellPos)));
    vec3 glow = vec3(0.0);
    // (no arrays of galaxies: indexed in a loop they go to slow memory on many GPUs; each one is
    // recomputed where it is needed instead, a hash)
    for (int j = -1; j <= 0; j++) {
        for (int i = -1; i <= 0; i++) {
            ivec2 c = corner + ivec2(i, j);
            bool on;
            vec2 node = linkNode(c, density, on);
            // its lines: right, up, and the two diagonals of its cell (most cells have one or both)
            for (int e = 0; e < 4; e++) {
                if (e >= 2 && hash12(vec2(c) + float(e) * 3.3) > 0.62) continue;
                ivec2 ca = e == 3 ? c + ivec2(1, 0) : c;
                ivec2 cb = e == 0 ? c + ivec2(1, 0) : (e == 1 ? c + ivec2(0, 1) : (e == 2 ? c + ivec2(1, 1) : c + ivec2(0, 1)));
                bool onA;
                bool onB;
                vec2 pa = e == 3 ? linkNode(ca, density, onA) : node;
                onA = e == 3 ? onA : on;
                vec2 pb = linkNode(cb, density, onB);
                if (!onA || !onB) continue;
                float da = length(pa);
                float db = length(pb);
                vec2 start = da < db ? pa : pb;
                vec2 end = da < db ? pb : pa;
                float grown = saturate(reach - min(da, db) / LINK_CELL);
                if (grown <= 0.0) continue;
                vec2 tip = mix(start, end, grown);
                float along;
                float dpx = segmentDistance(u, start, tip, along) / w;
                if (dpx > lineReach) continue;
                // each line its own colour (lineColour): thin, so thousands of them side by side
                // still read one by one
                vec3 colour = lineColour(vec2(c) * 1.37 + float(e) * 17.13, along * grown);
                float core = exp(-dpx / 0.5);
                float haze = exp(-dpx / 2.0) * 0.05;
                glow += colour * (core * 0.6 + haze) * pulse;
                if (grown < 1.0) glow += vec3(1.0) * exp(-length(u - tip) / w / 1.5) * 1.4;
            }
        }
    }
    // the galaxies themselves, each a small galaxy of its own, lit up once the lines reach it (a
    // galaxy is a few pixels across, so it can show in the cells next to its own)
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            ivec2 c = pc + ivec2(i, j);
            bool on;
            vec2 node = linkNode(c, density, on);
            if (!on || length(u - node) > w * 12.0) continue;
            float reached = step(length(node) / LINK_CELL, reach);
            vec3 shape = hash33(vec3(vec2(c), 61.0));
            glow += sheetGalaxy(u - node, w * (3.0 + 3.5 * shape.z), shape, randomColour(vec2(c) * 0.37 + 5.0), w,
                                0.55 + 0.6 * reached);
        }
    }
    return glow;
}

/** The sheet of galaxies as the ray `rd` from `ro` sees it. */
vec3 universeSheet(vec3 ro, vec3 rd, float pix) {
    vec3 n = universeNormal();
    float denom = dot(rd, n);
    if (denom > -1e-3) return vec3(0.0);
    vec3 rel = SpaceGalaxyCentre - ro;
    float t = dot(rel, n) / denom;
    if (t <= 0.0) return vec3(0.0);
    vec3 gx = normalize(cross(n, vec3(0.0, 0.0, 1.0)));
    vec3 gy = cross(n, gx);
    vec3 p = rd * t - rel;
    vec2 u = vec2(dot(p, gx), dot(p, gy));
    float w = t * pix / max(-denom, 0.2);

    vec3 col = vec3(0.0);
    // They appear one by one, slowly and then faster and faster: each galaxy has its moment in
    // SpaceUniverse (squared, so the first few come alone), and pops in with a short flash.
    float reveal = SpaceUniverse * SpaceUniverse;
    // the light of the galaxies too small to tell apart: a glow along the web, tinted by region, and
    // brightest where the filaments knot into superclusters
    float cell0 = GALAXY_CELL / w;
    if (cell0 < 3.0) {
        float rho = cosmicDensity(u, w, false);
        vec3 region = mix(vec3(1.0), cosmicColour(valueNoise(vec3(u / WEB_TILE_3 * 3.0, 5.3)) * 1.5), 0.5);
        // the knots, where thousands of galaxies crowd together, burn a warm white
        float knot = pow(rho, 4.0);
        vec3 tint = mix(region, vec3(1.0, 0.9, 0.75), saturate(knot * 2.0));
        // (dimmed once the lines spread, so their colours carry)
        col += tint * (pow(rho, 1.4) * 0.4 + knot * 0.35) * (1.0 - smoothstep(0.5, 3.0, cell0)) * reveal
             * (1.0 - 0.55 * SpaceWeb);
    }
    // the galaxies: the finest grid whose cells are a couple of pixels wide, and the two above it
    // As the view pulls out the finest grid fades away below two pixels a cell while a coarser one
    // fades in on top, so where the grids change over (a ring on screen) nothing jumps.
    int finest = int(max(ceil(log(2.0 * w / GALAXY_CELL) / log(3.0)), 0.0));
    // The web's density here, read once: the galaxies a few pixels round this one share it (reading
    // it per galaxy was dozens of texture reads a pixel).
    float densityFine = cosmicDensity(u, w, false);
    float densityCoarse = cosmicDensity(u, w, true);
    float finestFade = smoothstep(2.0, 6.0, GALAXY_CELL * pow(3.0, float(finest)) / w);
    if (finest == 0) finestFade = max(finestFade, smoothstep(2.0, 6.0, GALAXY_CELL / w));
    for (int level = finest; level < finest + 3; level++) {
        float size = GALAXY_CELL * pow(3.0, float(level));
        float fade = level == finest ? finestFade : (level == finest + 2 ? 1.0 - finestFade : 1.0);
        if (fade <= 0.0) continue;
        vec2 base = floor(u / size);
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                vec2 c = base + vec2(i, j);
                vec4 h = vec4(hash33(vec3(c, float(level) * 7.0 + 1.0)), hash12(c + float(level) * 3.1));
                vec2 centre = (c + 0.2 + 0.6 * h.xy) * size;
                // too far from this pixel to add anything: skip before any of the costly work
                float reach = max(GALAXY_CELL * 0.33, w * 6.0);
                if (length(u - centre) > reach) continue;
                if (h.w > (level >= 2 ? densityCoarse : densityFine) * 1.6) continue;
                float moment = hash12(c * 1.91 + float(level) * 5.7);
                if (moment > reveal) continue;
                float pop = 1.0 + 2.5 * exp(-(reveal - moment) * 90.0);
                vec3 shape = hash33(vec3(c, float(level) + 19.0));
                float radius = GALAXY_CELL * (0.06 + 0.14 * h.z);
                // the finest grid is dust; above it each one keeps a galaxy's shape, a few pixels across
                if (level > finest) radius = max(radius, w * (2.6 + 2.0 * h.z));
                // a colour of its own once it is big enough to see one (a point keeps its type's tint)
                vec3 tint = galaxyTint(hash12(c * 0.73 + float(level)));
                if (radius > w * 2.5) tint = mix(tint, randomColour(c * 0.91 + float(level)), 0.6);
                col += sheetGalaxy(u - centre, radius, shape, tint, w, (1.0 + 0.4 * float(level)) * fade * pop);
            }
        }
    }
    if (SpaceWeb > 0.001) col += linkWeb(u, w);
    // where thousands of lines and galaxies pile up, roll off softly instead of burning to white,
    // by the brightest channel so the colours keep their hue
    return col / (1.0 + 0.55 * max(max(col.r, col.g), col.b));
}

/** Earth from the real maps, turning slowly. */
vec3 shadeEarth(vec3 n, vec3 rd) {
    float spin = iTime * 0.01;
    vec3 m = vec3(n.x * cos(spin) - n.z * sin(spin), n.y, n.x * sin(spin) + n.z * cos(spin));
    vec2 uv = equirect(m);
    vec3 day = texture(PlanetsSampler, vec2(fract(uv.x), (6.0 + 2.0 * clamp(uv.y, 0.002, 0.998)) / 8.0)).rgb;
    vec3 night = vec3(texture(EarthExtraSampler, uv).r);
    float clouds = texture(EarthExtraSampler, uv + vec2(iTime * 0.002, 0.0)).g;
    vec3 sun = normalize(SpaceSun);
    float ndl = dot(n, sun);
    float lit = smoothstep(-0.12, 0.25, ndl);
    vec3 col = day * max(ndl, 0.0) * 1.25;
    // the sea catches the Sun
    float sea = saturate((day.b - max(day.r, day.g) * 0.9) * 6.0);
    float glint = exp((dot(reflect(-sun, n), -rd) - 1.0) * 60.0) * sea * lit;
    col += vec3(1.0, 0.95, 0.85) * glint * 0.6;
    col = mix(col, vec3(1.0) * max(ndl, 0.0), clouds * 0.85);
    col += night * vec3(1.0, 0.8, 0.55) * 1.6 * (1.0 - lit) * (1.0 - clouds * 0.7);
    // air: a thin blue rim, warmer at the terminator
    float rim = sqr(sqr(1.0 - saturate(dot(n, -rd))));
    col += mix(vec3(1.0, 0.5, 0.25), vec3(0.3, 0.55, 1.0), lit) * rim * (0.2 + 0.8 * smoothstep(-0.3, 0.3, ndl));
    return col;
}

// ---------------------------------------------------------------- the chapter's panels
//
// With a resource pack's panels of chapter 153, the Moon cut ends on the page: the 3D camera flies
// in until the Moon sits exactly where the first panel draws it (GarouAscensionScript), the sky and
// the Moon take on the panel's colours on the way, and the panel dissolves in while both keep
// closing in at the same rate. Then the panels follow by cuts, each with a slow 2D zoom.

/** A texel of the panel at `rect` in the stacked texture, at p in fractions of it (x right, y down), clamped inside it. */
vec3 panelTexelIn(vec4 rect, vec2 p) {
    vec2 size = rect.zw * vec2(textureSize(MoonPanelsSampler, 0));
    vec2 q = clamp(p, 0.5 / size, 1.0 - 0.5 / size);
    return texture(MoonPanelsSampler, rect.xy + q * rect.zw).rgb;
}

/** A texel of the panel whose colours the 3D view takes on. */
vec3 panelTexel(vec2 p) { return panelTexelIn(PanelGradeRect, p); }

/** A panel as its 2D camera `cam` shows it at screen point s (0..1, y up). */
vec3 drawPanelWith(vec4 rect, vec4 cam, vec2 s) {
    float aspect = OutSize.x / OutSize.y;
    vec2 p = vec2(cam.x + (s.x - 0.5) * aspect * cam.z / cam.w, cam.y - (s.y - 0.5) * cam.z);
    float outside = max(max(-p.x, p.x - 1.0), max(-p.y, p.y - 1.0));
    if (outside <= 0.0) return panelTexelIn(rect, p);
    // a panel narrower than the screen leaves its sides: its own edge fills them, carried straight
    // out at first and blurred and dimmed further away, so there is no line where it ends
    vec3 smear = vec3(0.0);
    float spread = 0.01 + outside * 0.25;
    for (int i = -3; i <= 3; i++) smear += panelTexelIn(rect, vec2(p.x, p.y + float(i) * spread));
    smear /= 7.0;
    return mix(panelTexelIn(rect, p), smear, smoothstep(0.0, 0.08, outside)) * mix(1.0, 0.8, smoothstep(0.0, 0.4, outside));
}

/** The panels on screen: one, or one dissolving into the next. */
vec3 drawPanel(vec2 s) {
    vec3 col = drawPanelWith(PanelRect, PanelCam, s);
    if (PanelBlend > 0.001) col = mix(col, drawPanelWith(PanelRect2, PanelCam2, s), PanelBlend);
    return col;
}

/** The first panel's drawn Moon: y of its outline at x (fractions of the panel; y down). */
float panelLimbY(float x) {
    float a = PanelMoon.w;
    float r = PanelMoon.z * a;                       // in panel heights
    float dx = (x - PanelMoon.x) * a;
    return PanelMoon.y - sqrt(max(r * r - dx * dx, 0.0));
}

/** The colour of the first panel's sky: high up, and just over the Moon's limb. */
void panelSkyColours(out vec3 high, out vec3 low) {
    high = (panelTexel(vec2(0.2, 0.05)) + panelTexel(vec2(0.5, 0.04)) + panelTexel(vec2(0.8, 0.05))) / 3.0;
    low = vec3(0.0);
    for (int i = -1; i <= 1; i++) {
        float x = clamp(PanelMoon.x + float(i) * 0.3, 0.05, 0.95);
        low += panelTexel(vec2(x, panelLimbY(x) - 0.07));
    }
    low /= 3.0;
}

/** The colour of the first panel's Moon, a little inside its limb. */
vec3 panelMoonColour() {
    vec3 sum = vec3(0.0);
    for (int i = -2; i <= 2; i++) {
        float x = clamp(PanelMoon.x + float(i) * 0.15, 0.05, 0.95);
        sum += panelTexel(vec2(x, min(panelLimbY(x) + 0.12, 0.97)));
    }
    return sum / 5.0;
}

/** The deep blue the page puts behind the Moon, brightest along its limb, with drifting haze. */
vec3 moonSkyColour(vec3 ro, vec3 rd) {
    vec3 toMoon = SpaceMoon - ro;
    float dist = length(toMoon);
    float angle = acos(clamp(dot(rd, toMoon / dist), -1.0, 1.0)) - asin(min(SpaceMoonRadius / dist, 1.0));
    vec3 col = mix(vec3(0.13, 0.4, 0.82), vec3(0.01, 0.07, 0.24), smoothstep(0.0, 0.9, angle));
    col += vec3(0.6, 0.8, 1.0) * exp(-max(angle, 0.0) / 0.025) * 0.45;
    col += vec3(0.25, 0.4, 0.6) * smoothstep(0.55, 0.9, valueNoise(rd * 6.0 + vec3(iTime * 0.02, 0.0, 0.0))) * 0.25;
    return col;
}

/**
 * The presence in space, standing on the Moon: the column of light rising out of it, a thread of
 * light reaching from its heart toward Earth as it points. Or the supplied picture. SpaceGod is
 * its head, SpaceGodScale its height, SpacePoint how far it points. Colour and coverage.
 */
vec4 spaceGod(vec3 ro, vec3 rd, float tScene, float pix) {
    float s = SpaceGodScale;
    vec3 base = SpaceGod - UP * s * 0.93;
    vec3 toEarth = normalize(-SpaceGod);
    if (pointImage) {
        vec3 fwd = normalize(vec3(toEarth.x, 0.0, toEarth.z));
        vec3 centre = base + UP * s * 0.5;
        return photoCard(GodPointSampler, GodPointDepthSampler, pointDepth, ro, rd, centre,
                         cardFacing(fwd, centre, ro), UP, s, 0.15, tScene);
    }
    return presenceLight(ro, rd, base, s, 0.0, pix, tScene, SpacePoint, toEarth);
}

/**
 * A streak of light across space: a bright head and a tail behind it a third of the way back, God's
 * white-blue or Garou's violet, seen from far off as a thread and close up as a burning bolt.
 */
vec3 spaceStreak(vec3 ro, vec3 rd, float pix, float tMax) {
    vec3 head = mix(StreakFrom, StreakTo, StreakHead) - ro;
    vec3 tail = mix(StreakFrom, StreakTo, max(StreakHead - 0.35, 0.0)) - ro;
    float tRay;
    float d = raySegment(rd, tail, head, tRay);
    // the body of the streak is hidden where something (the Moon it leaves) is in front of it; its
    // head, already out in front, glows regardless (cutting the glow too would leave a dark hole)
    float body = step(tRay, tMax);
    float width = max(0.012, tRay * pix * 1.2);
    // where the streak runs past the camera it fades out rather than ending on a hard edge
    float inFront = smoothstep(0.0, 0.08, tRay);
    // brighter toward the head
    float along = saturate(dot(rd * tRay - tail, head - tail) / max(dot(head - tail, head - tail), 1e-6));
    vec3 tint = StreakGod > 0.5 ? vec3(0.72, 0.85, 1.0) : vec3(0.82, 0.5, 1.0);
    vec3 col = mix(tint, vec3(1.0), exp(-d / (width * 0.4))) * (exp(-d / width) * 1.6 + exp(-d / (width * 6.0)) * 0.35)
             * (0.25 + 0.75 * along) * body;
    float headT = dot(head, rd);
    float dh = length(rd * max(headT, 0.0) - head);
    float headWidth = max(0.012, length(head) * pix * 1.2);
    col += vec3(1.0, 0.97, 1.0) * (exp(-dh / (headWidth * 1.5)) * 2.5 + exp(-dh / (headWidth * 8.0)) * 0.5) * step(0.0, headT);
    return min(col * inFront, vec3(3.0)) * StreakVisible;
}

vec3 renderSpace(vec2 uv) {
    vec3 fwd = normalize(SpaceTarget - SpaceEye);
    vec3 right = normalize(cross(fwd, length(SpaceUp) > 0.5 ? SpaceUp : UP));
    vec3 up = cross(right, fwd);
    float tanHalf = tan(radians(SpaceFov) * 0.5);
    vec2 ndc = uv * 2.0 - 1.0;
    vec3 rd = normalize(fwd + right * ndc.x * tanHalf * OutSize.x / OutSize.y + up * ndc.y * tanHalf);
    float pix = 2.0 * tanHalf / OutSize.y;
    vec3 ro = SpaceEye;
    vec3 sun = normalize(SpaceSun - ro);

    // the sky: the Milky Way seen from inside it, giving way to the galaxy seen from outside
    vec3 col = mix(milkyWay(rd) * 0.55 + starfield(rd) * 0.6,
                   starfield(rd) * 0.25, SpaceGalaxy);
#ifdef DRAWS_UNIVERSE
    if (SpaceUniverse > 0.001) {
        // out here the stars of our own galaxy are behind us; only the other galaxies remain
        col = mix(col, vec3(0.002, 0.002, 0.006), SpaceUniverse);
        col += universeSheet(ro, rd, pix) * smoothstep(0.0, 0.15, SpaceUniverse);
    }
#endif
    if (MoonSky > 0.001) col = mix(col, moonSkyColour(ro, rd), MoonSky);
    if (PanelGrade > 0.001) {
        // the first panel's sky: its colour over the limb, deepening up to the top of the frame,
        // with the thin glow the page draws along the limb
        vec3 high, low;
        panelSkyColours(high, low);
        vec3 limbGlow = panelTexel(vec2(PanelMoon.x, panelLimbY(PanelMoon.x) - 0.015));
        vec3 toMoon = SpaceMoon - ro;
        float dist = length(toMoon);
        float above = acos(clamp(dot(rd, toMoon / dist), -1.0, 1.0)) - asin(min(SpaceMoonRadius / dist, 1.0));
        float frame = radians(SpaceFov);
        vec3 sky = mix(low, high, smoothstep(0.05 * frame, 0.8 * frame, above));
        sky += max(limbGlow - low, 0.0) * exp(-max(above, 0.0) / (0.02 * frame));
        col = mix(col, sky, PanelGrade);
    }
    if (SpaceGalaxy > 0.001) col += galaxyDisc(ro, rd, pix) * SpaceGalaxy;
    float tBest = 1e30;

    // Out past the solar system the Sun is one star among billions: it, the planets, Earth, the
    // Moon and their orbits fade away rather than glowing on as points beside the galaxy.
    // (it is gone well before the galaxy comes into view: the whole system is a speck within it)
    float solarScale = 1.0 - smoothstep(3.8e4, 6.5e4, length(ro - SpaceSun));

    // the Sun: a disc with a corona when it is large enough, otherwise a bright star
    vec3 sunRel = SpaceSun - ro;
    const float SUN_RADIUS = 65.0;
    float sunDistance = length(sunRel);
    if (SUN_RADIUS / sunDistance > pix * 2.0) {
        float ts = raySphere(vec3(0.0), rd, sunRel, SUN_RADIUS);
        float along = max(dot(sunRel, rd), 0.0);
        float d = length(rd * along - sunRel);
        col += vec3(1.0, 0.85, 0.65) * exp(-max(d - SUN_RADIUS, 0.0) / (SUN_RADIUS * 0.5)) * 0.8;
        if (ts > 0.0) {
            tBest = ts;
            float limb = sqrt(saturate(1.0 - sqr(d / SUN_RADIUS)));
            col = vec3(1.0, 0.95, 0.85) * (0.6 + 0.6 * limb);
        }
    } else {
        col += vec3(1.0, 0.92, 0.8) * pointGlow(rd, sunRel, pix, 1.6) * 1.5 * (1.0 - PanelGrade) * solarScale;
    }

    // the orbits, faint, once the camera is out among the planets
    float orbitView = smoothstep(800.0, 4000.0, length(ro - SpaceSun)) * (1.0 - SpaceGalaxy) * solarScale;
    if (orbitView > 0.001) {
        vec3 e1 = normalize(-SpaceSun);
        vec3 normal = normalize(cross(e1, normalize(cross(UP, e1))));
        float denom = dot(rd, normal);
        if (abs(denom) > 1e-4) {
            float tp = dot(sunRel, normal) / denom;
            if (tp > 0.0) {
                float r = length(rd * tp - sunRel);
                float orbits[8] = float[8](1359.0, 1976.0, 2400.0, 3092.0, 6454.0, 9313.0, 14136.0, 18504.0);
                for (int i = 0; i < 8; i++) {
                    float px = abs(r - orbits[i]) / (tp * pix);
                    col += vec3(0.55, 0.35, 0.9) * exp(-px / 0.7) * 0.35 * orbitView;
                }
            }
        }
    }

    // the planets: spheres from the real maps when they are big enough, points of light otherwise
    // (the points go as the sky turns into the panel's, which has none)
    for (int i = 0; i < 7; i++) {
        vec4 pl = planetAt(i);
        vec3 rel = pl.xyz - ro;
        if (pl.w / length(rel) > pix * 1.5) {
            float t = raySphere(vec3(0.0), rd, rel, pl.w);
            if (t > 0.0 && t < tBest) {
                tBest = t;
                vec3 n = normalize(rd * t - rel);
                col = planetAtlas(i, n) * (0.08 + 0.92 * saturate(dot(n, normalize(SpaceSun - pl.xyz))));
            }
            if (i == 4) {
                // Saturn's ring, from the ring map in the atlas (cell 7): a disc from 1.25 to 2.3
                // radii, tilted, in front of the planet or hidden behind it
                vec3 ringNormal = normalize(vec3(0.18, 1.0, 0.3));
                float denom = dot(rd, ringNormal);
                if (abs(denom) > 1e-4) {
                    float tr = dot(rel, ringNormal) / denom;
                    float r = length(rd * tr - rel) / pl.w;
                    if (tr > 0.0 && tr < tBest && r > 1.25 && r < 2.3) {
                        vec4 ring = texture(PlanetsSampler, (vec2(1.0, 3.0) + vec2((r - 1.25) / 1.05, 0.5)) / vec2(2.0, 8.0));
                        col = mix(col, ring.rgb * 0.9, ring.a);
                    }
                }
            }
        } else {
            col += planetTint(i) * pointGlow(rd, rel, pix, 1.0) * 0.7 * (1.0 - PanelGrade) * solarScale;
        }
    }

    // the Moon and Earth, likewise
    vec3 moonRel = SpaceMoon - ro;
    if (SpaceMoonRadius / length(moonRel) > pix * 1.5) {
        float tm = raySphere(vec3(0.0), rd, moonRel, SpaceMoonRadius);
        if (tm > 0.0 && tm < tBest) {
            tBest = tm;
            vec3 n = normalize(rd * tm - moonRel);
            vec3 light = normalize(SpaceSun - SpaceMoon);
            vec3 toEye = normalize(ro - SpaceMoon);
            // the page's Moon is white and lit from the front
            if (MoonSky > 0.001) light = normalize(mix(light, normalize(UP * 0.7 + toEye), MoonSky));
            vec3 lunarLight = toLunar(light);
            // flying in from Garou's sky toward the panels, it stays lit as it was up there
            if (PanelLight > 0.5) lunarLight = SKY_MOON_LIGHT;
            col = moonSurface(toLunar(n), lunarLight, pix * tm / SpaceMoonRadius);
            if (PanelGrade > 0.001) {
                // the first panel's Moon: its colour, with a little of the model's craters left in it
                // (their light and shade around 1, never brightening the colour as a whole)
                float detail = clamp(lum(col) / 0.8, 0.6, 1.1);
                col = mix(col, panelMoonColour() * mix(1.0, detail, 0.35), PanelGrade);
            }
            if (MoonSky > 0.001) {
                col = mix(col, (col * 0.75 + 0.18) * vec3(0.82, 0.92, 1.1) * 1.3, MoonSky);
                col += vec3(0.55, 0.75, 1.0) * sqr(sqr(1.0 - saturate(dot(n, -rd)))) * 0.6 * MoonSky;
            }
        }
    } else {
        col += vec3(0.9, 0.9, 0.95) * pointGlow(rd, moonRel, pix, 0.8) * 0.6 * solarScale;
    }
    vec3 earthRel = -ro;
    if (1.0 / length(earthRel) > pix * 1.5) {
        float te = raySphere(vec3(0.0), rd, earthRel, 1.0);
        if (te > 0.0 && te < tBest) {
            tBest = te;
            vec3 n = normalize(rd * te - earthRel);
            col = shadeEarth(n, rd);
        } else if (length(ro) > 1.05) {
            // the atmosphere seen against space, a halo just outside the limb (not from inside it)
            float tc = max(dot(earthRel, rd), 0.0);
            float d = length(rd * tc - earthRel);
            if (tc < tBest) col += vec3(0.3, 0.55, 1.0) * exp(-max(d - 1.0, 0.0) / 0.025) * 0.6;
        }
    } else {
        col += vec3(0.4, 0.6, 1.0) * pointGlow(rd, earthRel, pix, 1.0) * 0.8 * (1.0 - PanelGrade) * solarScale;
    }


    if (SpaceGodScale > 0.0) {
        vec4 god = spaceGod(ro, rd, tBest, pix);
        col = mix(col, god.rgb, god.a);
    }
    if (StreakVisible > 0.001) col += spaceStreak(ro, rd, pix, tBest);
    return col;
}

// ---------------------------------------------------------------- manga

/**
 * How far into the scene a pixel is, along the view: for a perspective projection that depends on
 * the depth value alone, two multiply-adds and a divide (no matrix product per sample).
 */
float linearDepthAt(vec2 uv) {
    float d = texture(DepthSampler, uv).r;
    if (d >= SKY_DEPTH) return 1e5;
    float z = d * 2.0 - 1.0;
    return abs((InvProjMat[2][2] * z + InvProjMat[3][2]) / (InvProjMat[2][3] * z + InvProjMat[3][3]));
}

float inkEdges(vec2 uv, bool space) {
    vec2 px = 1.0 / OutSize;
    float c = space ? 0.0 : linearDepthAt(uv);
    float depthEdge = 0.0;
    float lumEdge = 0.0;
    float lc = lum(texture(DiffuseSampler, uv).rgb);
    for (int i = 0; i < 4; i++) {
        vec2 o = vec2(i == 0 ? 1.0 : (i == 1 ? -1.0 : 0.0), i == 2 ? 1.0 : (i == 3 ? -1.0 : 0.0)) * px * 1.5;
        if (!space) {
            float n = linearDepthAt(uv + o);
            depthEdge = max(depthEdge, abs(n - c) / min(n, c));
            lumEdge = max(lumEdge, abs(lum(texture(DiffuseSampler, uv + o).rgb) - lc));
        }
    }
    return max(smoothstep(0.06, 0.14, depthEdge), smoothstep(0.18, 0.32, lumEdge));
}


float speedLines(vec2 uv) {
    vec2 aspect = vec2(OutSize.x / OutSize.y, 1.0);
    vec2 d = (uv - Focus) * aspect;
    float r = length(d);
    float a = atan(d.y, d.x);
    float bands = 160.0;
    float id = floor((a / TAU + 0.5) * bands);
    float h = hash12(vec2(id, floor(iTime * 12.0)));
    float wedge = abs(fract((a / TAU + 0.5) * bands) - 0.5);
    float line = step(0.7, h) * (1.0 - smoothstep(0.0, 0.35 * h, wedge));
    return line * smoothstep(0.12 + 0.15 * h, 0.55, r);
}

// ---------------------------------------------------------------- main

void main() {
    // the world and space are both drawn while one dissolves into the other at a hand-over
    bool space = SpaceMix > 0.5;
    bool world = SpaceMix < 0.999;
    bool spaceSeen = SpaceMix > 0.001;
    pointImage = hasPicture(GodPointSampler);
    walkImage = hasPicture(GodWalkSampler);
    pointDepth = textureSize(GodPointDepthSampler, 0).x > 1;
    walkDepth = textureSize(GodWalkDepthSampler, 0).x > 1;
    vec3 col = vec3(0.0);
    vec3 spaceCol = vec3(0.0);
#ifdef DRAWS_SPACE
    if (spaceSeen) {
        // the 3D view, until the chapter's panel has dissolved over it
        if (PanelMix < 0.999) spaceCol = renderSpace(texCoord);
        if (PanelMix > 0.001) spaceCol = mix(spaceCol, drawPanel(texCoord), PanelMix);
        col = spaceCol;
    }
#endif
#ifdef DRAWS_WORLD
    if (world) {
        vec3 scene = texture(DiffuseSampler, texCoord).rgb;
        float depth = texture(DepthSampler, texCoord).r;
        bool sky = depth >= SKY_DEPTH;
        vec3 far = viewPos(texCoord, sky ? 1.0 : depth);
        vec3 rd = normalize(far);
        float sceneT = sky ? 1e6 : length(far);
        vec3 rdUp = normalize(viewPos(texCoord + vec2(0.0, 1.0 / OutSize.y), 1.0));
        float pix = max(acos(clamp(dot(rd, rdUp), -1.0, 1.0)), 1e-5);

        col = scene;
        if (sky) {
            vec3 night = starfield(rd) * mix(0.3, 1.0, Stars);
            vec4 m = skyMoon(rd, pix);
            night = mix(night + m.rgb * (1.0 - m.a), m.rgb, m.a);
            col = mix(col, night, SkyDark);
        } else {
            col *= mix(vec3(1.0), vec3(0.6, 0.63, 0.8), SkyDark);
        }
        vec4 funnel = typhoonFunnel(rd, sceneT);
        col = mix(col, funnel.rgb, funnel.a);

        // the beam of light bursting up out of Garou, lighting the ground round him
        vec3 garouFeet = HeadRel - vec3(0.0, 0.35, 0.0);
        col += columnOfLight(rd, sceneT, pix, garouFeet, garouFeet + UP * 600.0, 3.0, ArrivalFlash);
        if (!sky && ArrivalFlash > 0.001) col += vec3(1.0, 0.97, 0.9) * ArrivalFlash * exp(-length(far - garouFeet) / 14.0);
        vec4 walker = walkingPresence(rd, sceneT, pix);
        col = mix(col, walker.rgb, saturate(walker.a));

        // Garou falling from the Moon; the ground lights up under him as he comes
        col += meteorStreak(rd, sceneT, pix);
        if (!sky && Meteor > 0.001) col += vec3(0.85, 0.7, 1.0) * Meteor * Meteor * exp(-length(far - HeadRel) / 18.0) * 1.2;

        // the Sun and the Moon in his hand; the little Sun lights his hand and face
        if (!sky && GiftVisible > 0.001)
            col += vec3(1.0, 0.75, 0.45) * GiftVisible * (1.0 - GiftCrush) * exp(-length(far - GiftSunRel) / 1.2) * 0.8;
        vec3 giftLight;
        vec4 gifts = drawGifts(rd, sceneT, pix, giftLight);
        col = mix(col, gifts.rgb, gifts.a) + giftLight;
        if (spaceSeen) col = mix(col, spaceCol, SpaceMix);
    }
#endif

    // ink: dark outlines over the colour, and a little more saturation, like a coloured page
    // (the panels keep their own colours: the ink lets go as the 3D view turns into them)
    float ink = Ink * (1.0 - PanelGrade);
    if (ink > 0.001) {
        float edge = inkEdges(texCoord, space);
        col = mix(col, col * 0.06, edge * ink * 0.9);
        col = mix(vec3(lum(col)), col, 1.0 + 0.25 * ink);
        col = max(col, 0.0);
    }

    // the thin haze of atmosphere the camera passes through between the world and space: wisps
    // streaming past (down the screen when rising, up it when coming down), never thick enough to hide
    // anything, brightest at the middle of the dissolve
    if (CloudVeil > 0.001) {
        float aspect = OutSize.x / OutSize.y;
        vec2 q = (texCoord - 0.5) * vec2(aspect, 1.0);
        // radial streaming: the camera moves along its view, so the wisps fly out from the centre
        float r = length(q);
        vec2 dir = q / max(r, 1e-3);
        float flow = log(max(r, 0.02)) * 2.0 - iTime * 3.0 * VeilRise;
        float d = fbm(vec3(dir * 3.0, flow)) * 0.7 + fbm(vec3(dir * 7.0, flow * 1.7 + 3.1)) * 0.3;
        float wisp = smoothstep(0.45, 0.85, d) * smoothstep(0.05, 0.5, r);
        vec3 haze = mix(vec3(0.62, 0.74, 0.92), vec3(0.95, 0.97, 1.0), d) * mix(1.0, 0.5, SkyDark);
        col = mix(col, haze, saturate(CloudVeil * (0.12 + 0.3 * wisp)));
    }

    if (SpeedLines > 0.001) {
        vec3 inkLine = vec3(lum(col) < 0.5 ? 1.0 : 0.0);
        col = mix(col, inkLine, speedLines(texCoord) * SpeedLines);
    }
    col = mix(col, vec3(1.0), saturate(Flash));
    col = mix(col, 1.0 - col, saturate(Invert));

    // a NaN anywhere above would come out black on most GPUs: show the frame as it was instead
    if (any(isnan(col)) || any(isinf(col))) col = texture(DiffuseSampler, texCoord).rgb;
    fragColor = vec4(col, 1.0);
}
