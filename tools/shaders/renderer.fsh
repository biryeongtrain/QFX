
#include <minecraft:globals.glsl>
layout(location=7) flat in int qMode;
layout(location=8) in vec3 qP;
layout(location=9) in vec3 qN;
layout(location=10) in vec4 qCol;
layout(location=11) flat in ivec2 qBase;
layout(location=12) flat in float qT;
layout(location=13) in vec2 qUV;
layout(location=14) flat in vec3 qEye;
layout(location=15) flat in vec4 qMaterial;
const float QPI=3.14159265;
float qNoise(vec2 p){
    vec3 p3=fract(p.xyx*.1031);p3+=dot(p3,p3.yzx+33.33);
    return fract((p3.x+p3.y)*p3.z);
}
float qOpacity=1.;
// @library
vec3 qMap(int index){
    ivec2 coord=ivec2(clamp(qUV,0.,1.)*127.+.5)+ivec2(index%8*128,512+index/8*128);
    return texelFetch(Sampler0,qBase+coord,0).rgb;
}
vec3 qMappedNormal(vec3 n,vec3 sampleNormal){
    vec3 dx=dFdx(qP),dy=dFdy(qP);
    vec2 a=dFdx(qUV),b=dFdy(qUV);
    float det=a.x*b.y-b.x*a.y;
    if(abs(det)<1e-12)return n;
    vec3 tangent=(dx*b.y-dy*a.y)*sign(det);
    vec3 bitangent=(dy*a.x-dx*b.x)*sign(det);
    if(dot(tangent,tangent)<1e-14||dot(bitangent,bitangent)<1e-14)return n;
    vec3 v=sampleNormal*2.-1.;
    return normalize(n*v.z+normalize(tangent)*v.x+normalize(bitangent)*v.y);
}
vec3 qSurface(){
    if(qMode==26){
        float crest=1.-smoothstep(.025,.16,abs(qUV.y-.86));
        float arc=.78+.22*cos(9.*atan(qP.z,qP.x)-qT*7.);
        qOpacity=(1.-smoothstep(.72,1.,qT))*arc*(.34*qUV.y+.65*crest);
        return mix(vec3(.025,.45,.69),vec3(.84,1.,.96),crest);
    }
    if(qMode==14){
        ivec2 pixel=clamp(ivec2(qUV),ivec2(0),ivec2(127,2));
        int n=pixel.x+pixel.y*128;
        if(n<256)return texelFetch(Sampler0,qBase+ivec2(n%16,n/16),0).rgb;
        n=(n-256)*2;
        ivec2 a=qBase+ivec2(n%16,n/16);
        return vec3(texelFetch(Sampler0,a,0).a,texelFetch(Sampler0,a+ivec2(1,0),0).a,1.);
    }
    if(qMode==12)return qCol.rgb;
    vec3 p=qP;
    vec3 eye=normalize(qEye-p);
    float time=GameTime*1200.;
    float a=qT;
    if(qMode==10){
        if(fract(52.982*(fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715)))))>.55)discard;
        return vec3(.015,.033,.054);
    }
    if(qMode==6){
        float m=qUV.x,v=qUV.y;
        float f=(1.-smoothstep(0.,.93,m))*smoothstep(.18,.9,v)*(1.-smoothstep(68.,77.,a));
        float streak=fract(38.*v+sin(m*5.)*.35);
        if(f<.035||v<.42+m*.24||streak<m*.7||fract((1.-v)*14.)<.085)discard;
        return mix(vec3(.015,.36,.48),vec3(.56,1.,.95),clamp(f+step(.975,v),0.,1.));
    }
    if(qMode==7)return qCol.rgb*(.53+.45*qUV.y);
    if(qMode==8)return qCol.rgb*(.77+.4*qUV.y);
    vec3 n=normalize(qN);
    vec2 slope=qMaterial.w*vec2(1.02+.18*sin(a*.052359878),-.55+.12*cos(a*.052359878));
    vec3 key=normalize(vec3(-slope.x,1.,-slope.y));
    vec3 rim=normalize(vec3(.4,.32,-.86));
    float side=max(dot(key,n),0.);
    float edge=pow(max(0.,1.-abs(dot(n,eye))),3.);
    vec3 c=qCol.rgb;
    vec3 orm=vec3(1.),emission=vec3(0.);
    if(qMode==9){
        int flags=int(round(qCol.a))/8;
        if(qCol.a>.5){
            ivec2 coord=ivec2(clamp(qUV,0.,1.)*255.+.5)+ivec2(((int(round(qCol.a))%8)-1)*256,768);
            vec4 tex=texelFetch(Sampler0,qBase+coord,0);
            float cutoff=(flags&2)!=0?fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715)))):.5;
            if(tex.a<=cutoff)discard;
            if((flags&1)!=0){
                int offset=(int(round(qCol.a))%8-1)*3;
                n=qMappedNormal(n,qMap(offset));
                orm=qMap(offset+1);
                emission=4.*pow(qMap(offset+2),vec3(2.2));
            }
            c*=tex.rgb;
        }
        if((flags&4)!=0)return c+emission;
        if(qMaterial.z>0.)c*=1.+qMaterial.z*.23;
    }
    if(qMode!=9&&qCol.a==1.){
        float flicker=sin(time*5.+p.x+p.y*3.)*.035;
        vec3 base=c*(1.22+flicker);
        return base;
    }
    float brushed=qGrain(vec2(p.x+p.z*.53,p.y)*vec2(34.,108.))-.5;
    float rough=clamp(qMaterial.x*orm.y+.083*brushed,.16,.95);
    float metallic=qMaterial.y*orm.z;
    vec3 base=c*c;
    vec3 mn=normalize(n+vec3(.024*brushed,.013*brushed,-.022*brushed));
    vec3 spec=qShade(base,mn,eye,key,vec3(2.8,2.38,1.8),rough,metallic);
    vec3 reflectDir=reflect(-eye,mn);
    vec3 F=qFresnel(mix(vec3(.04),base,metallic),clamp(dot(mn,eye),0.,1.));
    float skyMask=smoothstep(-.32,.65,reflectDir.y);
    vec3 env=mix(vec3(.035,.125,.158),vec3(.47,.76,1.05),skyMask);
    float lightStrip=pow(clamp(1.-abs(abs(reflectDir.x)-.66),0.,1.),15.);
    env+=vec3(1.74,.85,.26)*lightStrip;
    spec+=F*env*(1.-rough*.67);
    if(qMode==5||qMode==9)
        spec+=qShade(base,mn,eye,rim,vec3(.72,2.8,3.45),rough,metallic);
    vec3 surface=qFinish(spec+base*vec3(.09,.19,.27));
    if(qMode==9)return surface*orm.r+emission+edge*vec3(.07,.21,.24)+c*qMaterial.z*1.06;
    c*=vec3(.26,.42,.55)+vec3(1.,.82,.58)*side*.94+vec3(.31,.86,1.)*max(dot(rim,n),0.)*.84;
    c+=pow(max(dot(n,normalize(key+eye)),0.),22.)*vec3(.54,.46,.31);
    c+=edge*vec3(.12,.31,.38);
    if(qMode==5){
        c+=vec3(.06,.27,.33)*max(0.,1.-abs(n.z))+.05*qCol.rgb;
        float engraved=sin(125.*(p.y+.4*sin(p.x*8.)+.14*p.z))*.5+.5;
        float scratch=qNoise(floor((p.xy+.5*p.z)*vec2(170.,430.)));
        vec3 halfV=normalize(eye+normalize(vec3(.64,.34,.73)));
        float spec=pow(max(0.,dot(halfV,n)),10.);
        c*=.72+.13*engraved+.12*scratch;
        c+=vec3(.38,.6,.71)*spec*(.19+scratch*.27);
        c+=vec3(.34,.73,.91)*pow(clamp(1.-abs(n.y+.43),0.,1.),6.)*.19;
        c*=.68+.32*smoothstep(.06,.86,p.y);
        c=mix(c,surface,.54);
        c+=vec3(.12,.72,.75)*exp(-abs(a-68.)*.76)*max(.06,.58-p.y*.16);
        c+=vec3(.72,.43,.19)*max(0.,n.x)*.31;
    }
    return c;
}
// @entry
    if(qMode>0){
        vec3 qLit=qSurface();
        float opacity=clamp(qOpacity,0.,1.);
        if(opacity<=.001)discard;
        #ifdef OIT_ALPHA_ONLY
            executeAlphaOnlyPhase(gl_FragCoord.z,opacity);
        #elif defined(OIT_ACCUMULATE)
            fragColor=sampleColorForAccumulation(vec4(qLit,opacity));
        #else
            fragColor=vec4(qLit,opacity);
        #endif
        return;
    }
