#version 330 core
uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform vec2 FocusPoint;
uniform float Strength;
uniform float Progress;
uniform float HitMark;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec3 source=texture(DiffuseSampler,texCoord).rgb;
    vec2 delta=texCoord-FocusPoint;
    delta.x*=OutSize.x/max(OutSize.y,1.0);
    float mask=1.0-smoothstep(.045,.21,length(delta));
    float luma=dot(source,vec3(.2126,.7152,.0722));
    float ink=smoothstep(.14,.29,luma);
    vec3 contrast=mix(vec3(.015,.02,.03),vec3(.96,.97,1.0),ink);
    float envelope=pow(1.0-smoothstep(.10,.70,Progress),2.0);
    float beat=envelope*Strength*.72*mask;
    vec3 color=mix(source,contrast,beat);
    // Local contact ink remains legible on an invulnerable player's first-person camera.
    float radius=length(delta);
    float angle=radius>1e-6?atan(delta.y,delta.x):0.0;
    float ray=pow(max(0.0,cos(angle*7.0+sin(angle*3.0)*.35)),18.0);
    float shape=ray*smoothstep(.014,.028,radius)*(1.0-smoothstep(.065,.095,radius));
    float edge=pow(max(0.0,cos(angle*7.0+sin(angle*3.0)*.35)),8.0)*smoothstep(.009,.023,radius)*(1.0-smoothstep(.07,.105,radius));
    float mark=HitMark*Strength*envelope;
    color=mix(color,vec3(.015,.02,.03),edge*mark*.98);
    color=mix(color,vec3(.96,.97,1.0),shape*mark*.8);
    fragColor=vec4(color,1.0);
}
