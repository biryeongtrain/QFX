#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
// @mode
layout(location=0) in vec2 texCoord;
layout(location=1) flat in vec3 eye;
layout(location=2) flat in vec3 center;
layout(location=3) flat in vec3 axisU;
layout(location=4) flat in vec3 axisV;
layout(location=5) flat in vec4 optics;
#ifdef TERRAIN
layout(location=6) flat in vec3 control;
#else
const vec3 control=vec3(0.);
#endif
layout(location=0) out vec4 fragColor;
uniform sampler2D MainSampler;
uniform sampler2D DepthSampler;
#ifdef CAST
uniform sampler2D CasterSampler;
// 24 vec4 slots cover 16 poses without exceeding the 32 varying limit.
layout(location=7) flat in uvec4 actors[16];
layout(location=23) flat in uvec4 directions[8];
#if defined(GRADE) && !defined(HALF_FIELD)
uniform sampler2D LightSampler;
#endif
#endif
float linearZ(vec2 uv){
    return optics.y/max(1e-7,textureLod(DepthSampler,uv,0.).r+optics.x);
}
vec3 rayAt(vec2 uv){
    vec2 v=uv*2.-1.;
    return center+axisU*v.x+axisV*v.y;
}
vec3 reproject(vec3 v,vec3 forward){
    float depth=dot(forward,v);
    vec3 dev=v/max(.0001,depth)-center;
    return vec3(vec2(dot(dev,axisU)/dot(axisU,axisU),dot(dev,axisV)/dot(axisV,axisV))*.5+.5,depth);
}
bool wet(vec2 p){
#ifdef GRADE
    return abs(p.x)<18.&&p.y> -19.&&p.y<16.;
#endif
    if((control.r!=90.&&control.r!=91.)||max(abs(p.x),abs(p.y))>=min(12.,control.g))return false;
    if(control.r==91.)return true;
    ivec2 cell=ivec2(floor(p))+ivec2(12);
    ivec3 rgb=ivec3(round(texelFetch(MainSampler,ivec2(2*(97+cell.y),0),0).rgb*255.));
    return (rgb.z+(rgb.y<<8)+(rgb.x<<16) & (1<<cell.x))!=0;
}
#ifdef TERRAIN
// @terrain
#endif
float chromaWater=0.;
vec3 chromaPlane=vec3(0.);
vec3 water(vec3 initial,vec3 ray,float z) {
    if(ray.y>=-.001||eye.y<.01)return initial;
#ifdef GRADE
    float t=(-.19-eye.y)/ray.y;
#else
    float t=-eye.y/ray.y;
#endif
    vec3 start=t*ray;
    vec3 p=eye+start;
    if(t>z+.055||!wet(p.xz))return initial;
    chromaWater=1.;chromaPlane=p;
    float time=GameTime*1200.;
    float h=sin(13.*p.x+32.*p.z+time*1.8);
    float w=cos(37.*p.x-11.*p.z+time*2.2);
    vec3 N=normalize(vec3(.007*w+.002*h,1.,.007*h+.004*sin(23.*p.x+time)));
    vec3 incoming=normalize(ray);
    vec3 reflected=reflect(incoming,N);
    vec3 forward=normalize(cross(axisV,axisU));
    if(dot(forward,center)<0.)forward=-forward;
    float fresnel=pow(1.-clamp(dot(-incoming,N),0.,1.),3.);
    vec3 tint=mix(initial,vec3(.045,.18,.24),.26);
    vec3 fallback=mix(tint,vec3(.53,.70,.78),.18+.35*fresnel);
#ifdef GRADE
    fallback=initial;
    float limit=24.;
    const int samples=12;
#else
    float limit=control.b;
    const int samples=24;
#endif
#ifdef TERRAIN
    vec4 hitTerrain=terrainRay(p,reflected,forward);
    if(hitTerrain.a>0.)return mix(tint,hitTerrain.rgb+fallback*(1.-hitTerrain.a),.60+.33*fresnel)+vec3(.01,.018,.02)*(h+.55*w);
#endif
    float last=.035;
    for(int i=1;i<=samples;i++){
        float dist=limit*float(i*(i+3))/float(samples*(samples+3));
        vec3 hit=reproject(start+dist*reflected,forward);
        if(hit.z<.1||any(greaterThan(abs(hit.xy-.5),vec2(.499))))break;
        float d=linearZ(hit.xy);
        if(hit.z>d && d>t-.08){
            float lo=last,hi=dist;
            for(int k=0;k<5;k++){
                float mid=(lo+hi)*.5;
                vec3 test=reproject(start+mid*reflected,forward);
                if(test.z>linearZ(test.xy))hi=mid;else lo=mid;
            }
            vec3 exact=reproject(start+hi*reflected,forward);
            float delta=exact.z-linearZ(exact.xy);
            if(delta<.26+.014*hi && hi*reflected.y>.047){
                vec2 edge=min(exact.xy,1.-exact.xy);
                float strength=smoothstep(0.,.026,min(edge.x,edge.y));
                vec3 reflection=textureLod(MainSampler,exact.xy,0.).rgb;
                return mix(tint,mix(fallback,reflection,strength),.60+.33*fresnel)+vec3(.01,.018,.02)*(h+.55*w);
            }
        }
        last=dist;
    }
#ifdef GRADE
    return initial;
#else
    return fallback+vec3(.011,.017,.018)*(h+.35*w);
#endif
}
#ifdef CAST
// Layer depths are stored in light space. Compare actual reconstructed receiver
// positions, so the same caster can cross a slope, a step, a vertical wall and the floor.
float layer(vec3 p,int cell,vec2 slope,vec3 shape){
    vec2 coord=(p.xz+slope*p.y)*(.5/shape.x)+.5;
    if(max(abs(coord.x-.5),abs(coord.y-.5))>.484)return 0.;
    int cols=textureSize(CasterSampler,0).x/128;
    ivec2 base=ivec2((cell%cols)*128,(cell/cols)*128);
    vec2 tex=coord*128.-.5;
    ivec2 floorUV=ivec2(floor(tex));
    vec2 f=fract(tex);
    bool reversed=slope.x<0.;
    vec4 nearest=texelFetch(CasterSampler,base+floorUV,0);
    vec2 gate=reversed?nearest.ba:nearest.rg;
    if(gate.x<.002&&gate.y>.998)return 0.;
    float sum=0.;
    for(int j=-1;j<=2;j++)for(int i=-1;i<=2;i++){
        vec2 weights=max(vec2(0.),2.-abs(vec2(i,j)-f));
        vec4 pair=texelFetch(CasterSampler,base+floorUV+ivec2(i,j),0);
        vec2 depths=(reversed?pair.ba:pair.rg)*shape.z-shape.y;
        float shade=smoothstep(.046,.16,depths.x-p.y);
        if((reversed?pair.b:pair.r)<.002)shade=0.;
        if(p.y>depths.y-.025)shade*=.23;
        sum+=weights.x*weights.y*shade;
    }
    return sum/16.;
}
vec2 lightSlope(uint bits){
    return (vec2(bits&65535u,bits>>16u)-vec2(0.,32768.))/32767.;
}
float shadow(vec3 position){
    float mask=0.;
    for(int i=0;i<16;i++){
        if(i>=int(optics.z))break;
        uvec4 a=actors[i];
        vec3 offset=(vec3(a.x&65535u,a.x>>16u,a.y&65535u)-32768.)/255.;
        vec3 p=position-offset;
        vec3 shape=vec3(a.y>>16u,a.z&65535u,a.z>>16u)*.125;
        if(shape.x<=0.||p.y>shape.z-shape.y||p.y< -8.)continue;
        float reach=shape.x+1.21*abs(p.y);
        if(max(abs(p.x),abs(p.z))>reach)continue;
        uvec4 d=directions[i/2];
        uvec2 bits=(i%2==0)?d.xy:d.zw;
        float signL=(a.w>>31u)==0u?1.:-1.;
        float first=layer(p,int(a.w&1023u),lightSlope(bits.x)*signL,shape);
        float second=layer(p,int((a.w>>10u)&1023u),lightSlope(bits.y)*signL,shape);
        mask=max(mask,mix(first,second,float((a.w>>20u)&2047u)/2047.));
        if(mask>.999)break;
    }
    return mask;
}
#endif
// @chroma
void main(){
    vec2 uv=chromaClean(texCoord);
    ivec2 pixel=ivec2(gl_FragCoord.xy);
#ifdef TERRAIN
    // Keep the in-band payload out of the resolved image and its reflection.
    if(optics.w>.5){
        ivec2 size=textureSize(MainSampler,0);
        int count=fieldWord(123);
        int cols=max(1,size.x/256);
        float rows=2.*float(tileRows(size.x/2)+3*((min(128,count)+cols-1)/cols));
        uv.y+=max(0.,rows-gl_FragCoord.y*.12)/float(size.y);
    }
#else
    if(pixel.y<2&&pixel.x<162&&optics.w>.5)uv.y+=2./float(textureSize(MainSampler,0).y);
#endif
    vec3 c=texture(MainSampler,uv).rgb;
    vec3 beforeWorld=c;
#ifdef HALF_FIELD
    float attenuation=0.;
#endif
    if(optics.w>.5){
        float z=linearZ(uv);
        vec3 ray=rayAt(uv);
#ifdef CAST
#ifdef LOCAL_SHADOWS
        if(textureLod(DepthSampler,uv,0.).r<=.000001)z=recoverDepth(ray,z);
#endif
        vec3 p=eye+ray*z;
#ifdef GRADE
        if(abs(p.y+.19)<.03 && abs(p.x)>2.95 && dot(p.xz,p.xz)>32.){
            c=water(c,ray,z);
#ifdef HALF_FIELD
            fragColor=vec4(c,1.);return;
#endif
        }
#endif
#ifdef TERRAIN
        c=water(c,ray,z);
#endif
#ifndef HALF_FIELD
#ifdef QFX_OPTICAL
        opScene(c,p,uv,ray,z);
        if(opReceiver>=0){chromaWater=0.;z=opEnd/length(ray);}
#ifdef TERRAIN
        else if(chromaWater>.5)c=opReflection(c,chromaPlane,ray);
#endif
#endif
        if(lampFlags!=0){
            vec3 lit=chromaShade(c,uv,mix(p,chromaPlane,chromaWater),chromaWater);
#ifdef QFX_OPTICAL
            // Inlaid metals and translucent glass have a lower diffuse response.
            if(opReceiver>=0){
                vec3 gain=max(lit-c,vec3(0.));
                c+=gain/(1.+gain*1.4)*(opKind==3?.78:opKind==2?.25:.44);
            }else
#endif
            c=lit;
        }
#endif
        if(z>.25 && z<96.&&optics.z>0.){
#ifdef HALF_FIELD
            attenuation=shadow(p)*.50;
#else
            float ambientShadow=shadow(p);
#ifdef LOCAL_SHADOWS
            ambientShadow*=1.-.8*localFill;
#endif
            c*=mix(vec3(1.),vec3(.23,.29,.37),ambientShadow);
#endif
        }
#ifdef QFX_OPTICAL
        c=opGlow(c,ray);
#endif
#else
        c=water(c,ray,z);
#endif
    }
#ifdef HALF_FIELD
    vec3 b=vec3(0.);
    vec2 texel=2.4/vec2(textureSize(MainSampler,0));
    for(int i=-1;i<=1;i+=2)for(int j=-1;j<=1;j+=2)
        b+=max(vec3(0.),texture(MainSampler,uv+vec2(i,j)*texel).rgb-.63);
    fragColor=vec4(b*.6975,attenuation);return;
#elif defined(GRADE)
    if(optics.w<.5){fragColor=vec4(c,1.);return;}
    vec3 l=texture(LightSampler,uv).rgb;
    c=mix(c,c*c*(3.-2.*c),.24)+(l+.46*vec3(l.r,l.g*.57,l.b*.67))*.51;
    c*=1.-dot(uv-.5,uv-.5)*.82;c+=vec3(.006,.014,.028);
#endif
    // See-through cinema text is already in MainSampler. Keep reflection, light
    // and grading out of the bars and the lower third while the dialogue fades.
    int hud=int(fract(optics.w)*256.);
    if(hud!=0){
        float bars=float(hud>>4)/15.;
        float box=float(hud&15)/15.;
        float frame=1.-smoothstep(.095,.16,min(texCoord.y,1.-texCoord.y));
        float caption=(1.-smoothstep(.23,.35,texCoord.y))*smoothstep(.18,.46,texCoord.x);
        c=mix(c,beforeWorld,max(bars*frame,box*caption));
    }
    fragColor=vec4(c,1.);
}
