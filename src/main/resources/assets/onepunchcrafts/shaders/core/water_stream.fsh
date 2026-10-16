#version 150
uniform float GameTime;
in vec2 ribbonUV;
in vec4 controls;
out vec4 fragColor;
float noise(float x) {
    float i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(fract(sin(i * 127.1) * 43758.5453), fract(sin((i + 1.0) * 127.1) * 43758.5453), f);
}
float wave(float u, float t) {
    return sin(u * 22.0 - t * 8.0) * 0.055 + sin(u * 51.0 - t * 13.0) * 0.022 + (noise(u * 14.0 - t * 5.0) - 0.5) * 0.035;
}
void main() {
    float t = GameTime * 1200.0;
    float u = ribbonUV.x;
    float v = ribbonUV.y;
    float bend = wave(u, t);
    float edge = abs(v - 0.5 + bend);
    float body = 1.0 - smoothstep(0.35, 0.5, edge);
    float bands = sin(u * 31.0 - t * 16.0 + sin(v * 11.0 + u * 9.0) * 1.4);
    float cyan = smoothstep(-0.15, 0.05, bands + v * 0.9);
    vec3 color = mix(vec3(0.015, 0.065, 0.38), vec3(0.025, 0.65, 0.94), cyan);
    float line1 = 1.0 - smoothstep(0.008, 0.035, abs(v - 0.28 - bend));
    float line2 = 1.0 - smoothstep(0.006, 0.024, abs(v - 0.72 + bend * 0.6));
    float broken = smoothstep(-0.5, 0.1, sin(u * 63.0 - t * 22.0));
    float streak = max(line1, line2 * broken);
    color = mix(color, vec3(0.75, 0.99, 1.0), streak);
    float alpha = body * controls.a * (0.65 + cyan * 0.25);
    if (controls.r > 0.5) {
        float core = exp(-28.0 * (v - 0.5) * (v - 0.5));
        color = vec3(0.025, 0.65, 1.0);
        alpha = core * controls.a * 0.12;
    }
    if (alpha < 0.003) discard;
    fragColor = vec4(color, alpha);
}
