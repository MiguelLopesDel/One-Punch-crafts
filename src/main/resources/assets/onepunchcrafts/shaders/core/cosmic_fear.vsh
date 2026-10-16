#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform sampler2D Sampler2;
out vec3 cosmicPoint;
out vec3 surfaceNormal;
out vec2 materialCoords;
out vec3 worldLight;
out float fogDistance;
out vec3 viewPosition;
void main() {
    vec4 p = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * p;
    cosmicPoint = (Color.rgb * vec3(48.0,64.0,48.0) - vec3(24.0)) / 16.0;
    surfaceNormal = Normal;
    materialCoords = UV0;
    worldLight = texelFetch(Sampler2, UV2 / 16, 0).rgb;
    fogDistance = length(p.xyz);
    viewPosition = p.xyz;
}
