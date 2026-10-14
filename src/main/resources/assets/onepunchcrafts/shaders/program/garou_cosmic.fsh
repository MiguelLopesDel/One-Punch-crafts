#version 330 core

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform vec2 FocusPoint;
uniform float FocusValid;
uniform float BodyDistort;
uniform float ExposureDrop;
uniform float Starfield;
uniform float Flash;
uniform float Ripple;
uniform float Aberration;
uniform float iTime;

in vec2 texCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void main() {
    float aspect = OutSize.x / max(OutSize.y, 1.0);
    vec2 focus = mix(vec2(0.5), FocusPoint, FocusValid);
    vec2 rel = texCoord - focus;
    vec2 relA = vec2(rel.x * aspect, rel.y);
    float distanceToFocus = length(relA);
    vec2 direction = distanceToFocus > 1e-5 ? relA / distanceToFocus : vec2(0.0);

    // A moving lens is local to the silhouette/impact instead of making the
    // whole scene swim. The secondary sine prevents it from tracking the mesh
    // as a rigid decal.
    float nearFocus = exp(-distanceToFocus * 5.0) * FocusValid;
    float rippleRing = exp(-pow(distanceToFocus - (0.12 + fract(iTime * 0.9) * 0.52), 2.0) * 90.0);
    float displacement = BodyDistort * nearFocus + Ripple * rippleRing * FocusValid;
    displacement += sin(iTime * 2.1 + distanceToFocus * 22.0) * BodyDistort * 0.16 * nearFocus;
    vec2 uv = texCoord + vec2(direction.x / max(aspect, 1e-3), direction.y) * displacement;
    uv = clamp(uv, vec2(0.001), vec2(0.999));

    vec2 chroma = direction * Aberration / OutSize;
    vec3 color;
    color.r = texture(DiffuseSampler, clamp(uv + chroma, vec2(0.001), vec2(0.999))).r;
    color.g = texture(DiffuseSampler, uv).g;
    color.b = texture(DiffuseSampler, clamp(uv - chroma, vec2(0.001), vec2(0.999))).b;

    // Cosmic attacks lower scene exposure first; only then do sparse stars and
    // a slow nebula appear in darker parts of the frame.
    color *= 1.0 - ExposureDrop * (0.55 + 0.45 * nearFocus);
    vec2 fieldUv = texCoord * vec2(aspect, 1.0) * 95.0 + vec2(iTime * 0.11, -iTime * 0.07);
    vec2 cell = floor(fieldUv);
    vec2 local = fract(fieldUv) - 0.5;
    float star = step(0.992, hash21(cell)) * smoothstep(0.06, 0.0, length(local));
    float nebula = 0.5 + 0.5 * sin(texCoord.x * 7.0 + texCoord.y * 11.0 + iTime * 0.32);
    float darkness = 1.0 - dot(color, vec3(0.2126, 0.7152, 0.0722));
    color += vec3(0.30, 0.48, 1.0) * star * Starfield * (0.35 + darkness * 0.65);
    color += vec3(0.16, 0.03, 0.34) * nebula * Starfield * darkness * 0.13;
    color = mix(color, vec3(1.04), clamp(Flash, 0.0, 1.0));

    fragColor = vec4(color, 1.0);
}
