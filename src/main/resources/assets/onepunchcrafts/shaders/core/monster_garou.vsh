#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform sampler2D Sampler2;
out vec3 shellNormal;
out vec3 shellPosition;
out vec2 materialCoords;
out vec4 illumination;
out float fogDistance;
void main() {
    vec4 p = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * p;
    shellNormal = Normal;
    shellPosition = Position;
    materialCoords = UV0;
    illumination = Color * texelFetch(Sampler2, UV2 / 16, 0);
    fogDistance = length(p.xyz);
}
