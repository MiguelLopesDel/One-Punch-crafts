#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 uv;
out vec4 data;
void main(){vec4 view=ModelViewMat*vec4(Position,1.0);gl_Position=ProjMat*view;uv=UV0;data=Color;}
