#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float GameTime;
out vec2 ribbonUV;
out vec4 controls;
void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position + vec3(0.0, sin(UV0.x * 41.0 - GameTime * 72000.0) * 0.0015, 0.0), 1.0);
    ribbonUV = UV0;
    controls = Color;
}
