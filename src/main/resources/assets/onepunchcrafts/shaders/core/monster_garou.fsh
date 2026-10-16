#version 150
in vec3 shellNormal;
in vec3 shellPosition;
in vec2 materialCoords;
in vec4 illumination;
in float fogDistance;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
out vec4 fragColor;
void main() {
    vec3 n = normalize(shellNormal);
    float facing = abs(dot(n, normalize(vec3(-0.35, 0.72, -0.6))));
    float bands = mix(0.36, 0.72, smoothstep(0.28, 0.32, facing));
    bands = mix(bands, 1.0, smoothstep(0.72, 0.76, facing));
    float material = materialCoords.x;
    float variation = materialCoords.y;
    vec3 base = vec3(0.065, 0.077, 0.095);
    float specular = pow(abs(dot(n, normalize(vec3(0.3,0.2,-1.0)))), 22.0);
    vec3 color = base * (0.65 + bands * 1.8) + vec3(0.22,0.25,0.29) * specular;
    color *= 0.92 + variation * 0.16;
    if (material > 0.5 && material < 1.5)
        color = vec3(0.18,0.205,0.235) * bands + vec3(0.28) * specular;
    if (material > 1.5 && material < 3.5) {
        color = material < 2.5 ? vec3(0.78,0.86,0.91) : vec3(0.98,0.99,1.0);
        color *= 0.92 + variation * 0.08;
    }
    if (material > 3.5 && material < 4.5) color = vec3(0.095,0.105,0.12) * (0.55 + bands);
    if (material > 4.5) color = vec3(0.008,0.01,0.014);
    vec3 ambient = illumination.rgb;
    // Cracks remain readable in shadow without turning the whole body into a light source.
    if (material > 1.5 && material < 3.5) ambient = max(ambient, vec3(0.38));
    color *= ambient * ColorModulator.rgb;
    float fog = clamp((fogDistance-FogStart)/max(0.001,FogEnd-FogStart),0.0,1.0);
    fragColor = vec4(mix(color,FogColor.rgb,fog*FogColor.a),illumination.a*ColorModulator.a);
}
