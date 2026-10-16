#version 150
uniform float GameTime;
in vec2 ribbonUV;
in vec4 controls;
out vec4 fragColor;
void main() {
    float u = ribbonUV.x;
    float v = ribbonUV.y;
    float time = GameTime * 1200.0;
    float alive = controls.g;
    float edge = smoothstep(0.72, 0.91, v) * (1.0 - smoothstep(0.96, 1.0, v));
    float whiteLine = smoothstep(0.88, 0.94, v) * (1.0 - smoothstep(0.96, 1.0, v));
    float silhouette = smoothstep(0.01, 0.08, v) * (1.0 - smoothstep(0.97, 1.0, v));
    float scroll = sin(u * 95.0 - time * 60.0 + v * 4.0);
    float broken = smoothstep(-0.7, -0.35, sin(u * 67.0 - time * 23.0));
    float fragment = mix(broken, 1.0, smoothstep(0.25, 0.65, alive));
    // controls.b picks the palette: 1 Bomb's blue wind; 0.75 white-hot (impact flashes);
    // 0.5 ink (black body, red rim: speed lines); 0 crimson (the Cross Fang's wind, God Slayer's blows)
    bool crimson = controls.b < 0.25;
    bool ink = controls.b >= 0.25 && controls.b < 0.6;
    bool white = controls.b >= 0.6 && controls.b < 0.9;
    vec3 body = crimson ? vec3(0.62, 0.03, 0.07) : ink ? vec3(0.025, 0.008, 0.012) : white ? vec3(0.95, 0.88, 0.86) : vec3(0.025, 0.16, 0.38);
    vec3 rim = crimson ? vec3(1.0, 0.10, 0.14) : ink ? vec3(0.75, 0.04, 0.07) : white ? vec3(1.0, 1.0, 1.0) : vec3(0.04, 0.72, 1.0);
    vec3 line = crimson ? vec3(1.0, 0.62, 0.58) : ink ? vec3(1.0, 0.25, 0.25) : white ? vec3(1.0, 1.0, 1.0) : vec3(0.87, 0.99, 1.0);
    vec3 color = mix(body, rim, edge);
    color = mix(color, line, whiteLine);
    float etched = smoothstep(0.97, 1.0, scroll) * smoothstep(0.15, 0.4, v);
    color += (crimson || ink ? vec3(0.3, 0.06, 0.05) : white ? vec3(0.0) : vec3(0.10, 0.25, 0.3)) * etched;
    float alpha = silhouette * fragment * controls.a * ((crimson ? 0.62 : ink ? 0.8 : white ? 0.3 : 0.42) + edge * 0.55);
    if (controls.r > 0.5) {
        color = crimson || ink ? vec3(1.0, 0.06, 0.10) : white ? vec3(1.0, 0.92, 0.9) : vec3(0.025, 0.6, 1.0);
        alpha = exp(-42.0 * (v - 0.82) * (v - 0.82)) * controls.a * 0.065 * fragment;
    }
    if (alpha < 0.003) discard;
    fragColor = vec4(color, alpha);
}
