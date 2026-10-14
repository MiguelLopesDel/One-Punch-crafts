#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform int FogShape;

out float vertexDistance;
out vec2 surfaceUv;
out vec4 surfaceControl;
out vec3 viewNormal;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = fog_distance(ModelViewMat, IViewRotMat * Position, FogShape);
    surfaceUv = UV0;
    // ModelPart supplies this channel after all limb transforms, so the pulse
    // follows the actual arm/leg currently being animated.
    surfaceControl = Color;
    viewNormal = normalize(mat3(ModelViewMat) * Normal);
}
