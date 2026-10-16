#version 150
in vec3 cosmicPoint;
in vec3 surfaceNormal;
in vec2 materialCoords;
in vec3 worldLight;
in float fogDistance;
in vec3 viewPosition;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
out vec4 fragColor;
float hash(vec3 p) { return fract(sin(dot(p,vec3(127.1,311.7,74.7))) * 43758.5453); }
float noise(vec3 p) {
    vec3 i=floor(p),f=fract(p); f=f*f*(3.0-2.0*f);
    return mix(mix(mix(hash(i),hash(i+vec3(1,0,0)),f.x),mix(hash(i+vec3(0,1,0)),hash(i+vec3(1,1,0)),f.x),f.y),
               mix(mix(hash(i+vec3(0,0,1)),hash(i+vec3(1,0,1)),f.x),mix(hash(i+vec3(0,1,1)),hash(i+vec3(1)),f.x),f.y),f.z);
}
float clouds(vec3 p) {
    return noise(p)*.57+noise(p*2.07+vec3(4.1,7.3,2.8))*.29+noise(p*4.19+13.7)*.14;
}
vec3 stars(vec3 p,float scale,float threshold,float time) {
    vec3 q=p*scale+vec3(time*1.2,time*.42,0),cell=floor(q);
    vec2 f=fract(q.xy)-.5;
    float seed=hash(cell);
    float aa=max(length(fwidth(q.xy))*.42,.025);
    if(seed<threshold) return vec3(0);
    vec2 offset=vec2(hash(cell+13.0),hash(cell+29.0))-.5;
    vec2 delta=f-offset*.65;
    float d=length(delta);
    float core=1.0-smoothstep(.012,.012+aa,d);
    float halo=exp(-d*26.0)*.19;
    float brightness=.35+seed*seed*1.1;
    float twinkle=.67+.33*sin(time*(2.0+seed*2.0)+seed*80.0);
    float temperature=hash(cell+71.0);
    vec3 tint=mix(vec3(.28,.58,1.0),vec3(1.0,.73,.38),temperature);
    tint=mix(tint,vec3(1.0,.18,.5),smoothstep(.78,.98,temperature)*.65);
    // Only rare stars have a small diffraction cross, bounded to their cell.
    float crossGlow=exp(-abs(delta.x)*120.0-abs(delta.y)*15.0)
                   +exp(-abs(delta.y)*120.0-abs(delta.x)*15.0);
    crossGlow*=step(.992,seed)*.35;
    return tint*(core+halo+crossGlow)*brightness*twinkle*step(threshold,seed);
}
vec3 galaxy(vec2 p,vec2 center,float angle,float size,float time) {
    p-=center;float c=cos(angle),s=sin(angle);p=mat2(c,-s,s,c)*p/size;
    p.y*=1.55;float r=length(p),a=atan(p.y,p.x);
    float spiral=.5+.5*cos(a*2.0-r*12.0+time*2.8);
    float arms=pow(spiral,3.0)*exp(-r*2.0);
    float dust=exp(-r*2.5)*(.65+.35*sin(a*3.0+r*14.0-time*.5));
    float core=exp(-r*r*75.0);
    float hue=.5+.5*sin(a*1.5+r*5.0-time*.35);
    vec3 armColor=mix(vec3(.22,.38,1.0),vec3(.98,.12,.58),hue);
    vec3 warmHalo=vec3(.80,.26,.075)*exp(-r*r*12.0)*.45;
    return armColor*arms+vec3(.34,.07,.42)*dust+warmHalo+vec3(1.35,.91,.44)*core;
}
void main() {
    vec3 p=cosmicPoint,n=normalize(surfaceNormal);
    float time=GameTime*1200.0;
    vec3 drift=vec3(time*.5,-time*.22,time*.16);
    float warp=noise(p*2.7+drift*.4);
    float cloud=clouds(p*4.0+vec3(warp*.85)+drift);
    float filaments=noise(p*13.0+vec3(warp*2.0)-drift*.65);
    float lane=p.x*.8+p.y*.59+sin(p.y*3.2+time*.3)*.17;
    float band=exp(-pow((lane+(warp-.5)*.5)*2.2,2.0));
    float nebula=smoothstep(.28,.72,cloud)*band;
    float dust=1.0-smoothstep(.3,.56,filaments);
    vec3 blue=vec3(.045,.20,.78),violet=vec3(.38,.07,.70),magenta=vec3(.86,.06,.38);
    float hue=.5+.5*sin(p.x*5.0-p.y*3.5+p.z*4.0+warp*2.0);
    vec3 nebulaColor=mix(blue,violet,smoothstep(.15,.6,hue));
    nebulaColor=mix(nebulaColor,magenta,smoothstep(.55,.9,hue));
    nebulaColor=mix(nebulaColor,vec3(.92,.32,.10),smoothstep(.72,.93,filaments)*.65);
    float face=1.0-smoothstep(-.12,.02,p.y);
    vec3 color=vec3(.020,.012,.052);
    color+=nebulaColor*nebula*(.85+filaments*.85)*mix(1.0,.1,face);
    color+=vec3(.34,.035,.28)*pow(cloud,3.0)*.65*mix(1.0,.12,face);
    // A broad chromatic wash keeps the face colorful without paired bright patches.
    color+=mix(vec3(.025,.035,.10),vec3(.10,.015,.075),.5+.5*sin(p.x*3.0-p.y))*face;
    color*=1.0-dust*nebula*.52;
    // Galaxies remain below the neck; the face has no isolated eye-like core.
    float body=smoothstep(-.05,.1,p.y);
    color+=galaxy(p.xy,vec2(-.04,.23),.35,.44,time)*body;
    color+=galaxy(p.xy,vec2(.10,.68),-.5,.29,-time)*body*.9;
    color+=galaxy(p.xy,vec2(.43,.36),.7,.23,time*.8)*body*.8;
    color+=galaxy(p.xy,vec2(-.13,1.15),-.3,.24,-time*.7)*body*.7;
    // Rest-space derivatives keep projections stable across front, side and back.
    vec3 restNormal=abs(normalize(cross(dFdx(p),dFdy(p))+vec3(.00001)));
    vec3 starCoordinates=p;
    if(restNormal.x>restNormal.z && restNormal.x>restNormal.y) starCoordinates=p.yzx;
    else if(restNormal.y>restNormal.z) starCoordinates=p.zxy;
    vec3 starField=stars(starCoordinates,53.0,.66,time);
    color+=starField+stars(p+vec3(8.0),23.0,.94,-time*.35)*.9;
    float diffuse=.4+.6*abs(dot(n,normalize(vec3(-.35,.72,-.6))));
    color*=.78+.22*diffuse;
    float rim=pow(1.0-clamp(abs(dot(n,normalize(-viewPosition))),0.0,1.0),3.5);
    color+=mix(vec3(.10,.40,.95),vec3(.85,.10,.47),cloud)*rim*.72;
    // The colored anatomical edges echo the blue, magenta and amber cover lighting.
    if(materialCoords.x>.5 && materialCoords.x<2.5) {
        float wave=pow(.5+.5*sin(p.y*7.0-p.x*3.0-time*2.4),10.0);
        float edgeHue=.5+.5*sin(p.y*2.7+p.x*4.5+cloud*1.5);
        vec3 edgeColor=mix(vec3(.23,.48,1.0),vec3(.95,.19,.60),edgeHue);
        edgeColor=mix(edgeColor,vec3(1.0,.61,.22),smoothstep(.65,.88,filaments)*.65);
        color=mix(edgeColor,vec3(.86,.90,1.0),wave*.5)
              *max(diffuse,.6)*max(worldLight,vec3(.8));
    } else color*=max(worldLight,vec3(.9));
    // Soft shoulder for luminous cores keeps the richer colors from clipping to white.
    color=vec3(1.0)-exp(-color*1.2);
    float fog=clamp((fogDistance-FogStart)/max(.001,FogEnd-FogStart),0.0,1.0);
    fragColor=vec4(mix(color*ColorModulator.rgb,FogColor.rgb,fog*FogColor.a),1.0);
}
