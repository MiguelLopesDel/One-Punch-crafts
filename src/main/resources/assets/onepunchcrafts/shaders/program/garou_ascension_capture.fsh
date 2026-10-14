#version 330 core

// Keeps the manga panel. On its capture frame the current image is stored; on every other
// frame the previous copy is carried forward, so the panel survives while the world moves.

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;
uniform float Capture;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    fragColor = vec4(Capture > 0.5 ? texture(DiffuseSampler, texCoord).rgb : texture(PrevSampler, texCoord).rgb, 1.0);
}
