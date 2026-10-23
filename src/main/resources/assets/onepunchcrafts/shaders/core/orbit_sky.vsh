#version 150
// The orbit dimension's sky: one quad over the whole screen, each pixel's view direction rebuilt from the
// projection and the camera rotation (OrbitSky).
in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec3 dir;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
    vec4 view = inverse(ProjMat) * vec4(Position.xy, 1.0, 1.0);
    dir = (inverse(ModelViewMat) * vec4(view.xyz / view.w, 0.0)).xyz;
}
