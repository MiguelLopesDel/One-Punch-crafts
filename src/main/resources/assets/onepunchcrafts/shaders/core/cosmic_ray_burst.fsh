#version 150
uniform float GameTime;
in vec2 uv;
in vec4 data;
out vec4 fragColor;
float noise2(vec2 p){
    vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);
    float a=fract(sin(dot(i,vec2(127.1,311.7)))*43758.5453);
    float b=fract(sin(dot(i+vec2(1.0,0.0),vec2(127.1,311.7)))*43758.5453);
    float c=fract(sin(dot(i+vec2(0.0,1.0),vec2(127.1,311.7)))*43758.5453);
    float d=fract(sin(dot(i+vec2(1.0),vec2(127.1,311.7)))*43758.5453);
    return mix(mix(a,b,f.x),mix(c,d,f.x),f.y);
}
void main(){
    float time=GameTime*1200.0;
    if(data.r<0.25){fragColor=vec4(0.001,0.001,0.004,data.g);return;}
    vec3 violet=vec3(0.7,0.19,1.0);
    float alpha;
    vec3 color;
    if(data.r<0.75){
        float angle=uv.x-time*4.0+uv.y*5.0;
        vec2 p=vec2(cos(angle),sin(angle))*(1.0+uv.y*3.0);
        float turbulence=noise2(p*3.0+time*0.7)*0.65+noise2(p*7.0-time)*0.35;
        float band=exp(-uv.y*2.7)*(0.65+0.35*turbulence);
        color=mix(violet,vec3(1.0,0.85,0.64),exp(-uv.y*5.0));
        color=mix(color,vec3(1.0),exp(-uv.y*14.0)*0.85+turbulence*0.12);
        alpha=band*(1.0-smoothstep(0.65,1.0,uv.y));
    }else{
        float filament=pow(0.5+0.5*sin(uv.x*13.0+uv.y*6.0-time*28.0+sin(uv.y*20.0-time*9.0)*0.5),3.0);
        color=mix(vec3(0.24,0.48,1.0),vec3(1.0),0.65+filament*0.35);
        alpha=(0.55+0.4*filament)*(1.0-smoothstep(0.65,1.0,uv.y));
    }
    alpha*=data.g;
    if(alpha<0.005)discard;
    fragColor=vec4(color,alpha);
}
