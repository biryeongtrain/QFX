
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
float qBand(float d,float w){return 1.-smoothstep(w,w+max(.001,fwidth(d)),abs(d));}
vec4 qCube(vec3 d){
    vec3 a=abs(d);
    vec2 uv;int f;
    if(a.x>=max(a.y,a.z)){uv=vec2(d.x>0.?-d.z:d.z,-d.y)/a.x;f=d.x>0.?0:1;}
    else if(a.y>=a.z){uv=vec2(d.x,d.y>0.?d.z:-d.z)/a.y;f=d.y>0.?2:3;}
    else{uv=vec2(d.z>0.?d.x:-d.x,-d.y)/a.z;f=d.z>0.?4:5;}
    ivec2 xy=ivec2(f%3,f/3)*320+ivec2(clamp(floor((uv*.5+.5)*320.),vec2(0),vec2(319)));
    return texelFetch(Sampler0,qBase+ivec2(0,176)+xy,0);
}
vec3 qProbe(vec3 start,vec3 d){
    vec4 fallback=qCube(d);
    int count=clamp(int(qT),0,22);
    if(count<2)return vec3(.08,.21,.26);
    float last=0.;
    for(int i=1;i<=22;i++){
        if(i>count)break;
        float t=28.*float(i)/float(count);
        vec3 v=start+t*d;
        vec4 tex=qCube(v);
        if(tex.a<.999 && length(v)>tex.a*42.5){
            float lo=last,hi=t;
            for(int k=0;k<3;k++){
                float mid=.5*(lo+hi);
                vec3 b=start+mid*d;
                vec4 h=qCube(b);
                if(h.a<.999&&length(b)>h.a*42.5){hi=mid;tex=h;}else lo=mid;
            }
            if(abs(length(start+hi*d)-tex.a*42.5)<.72)return tex.rgb;
        }
        last=t;
    }
    return fallback.rgb;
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
    if(qMode>=15)return vSurface();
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
    float d=length(qEye-p);
    float a=qT;
    if(qMode==1){
        vec3 dir=normalize(p);
        vec3 sky=qCube(dir).rgb;
        float moon=length(dir-vec3(0.,.323,-.9464));
        float corona=exp(-abs(moon-.125)*150.);
        sky=mix(sky,vec3(.021,.064,.11)+.022*sin(dir.y*25.+dir.x*3.),1.-smoothstep(.122,.126,moon));
        sky+=vec3(1.,.98,.79)*corona;
        sky+=vec3(.29,.68,.73)*qBand(moon-.154,.0011);
        sky+=vec3(.48,.61,.7)*qBand(moon-.165,.00045);
        return sky;
    }
    if(qMode==10){
        if(fract(52.982*(fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715)))))>.55)discard;
        return vec3(.015,.033,.054);
    }
    if(qMode==3||qMode==4||qMode==11){
        vec2 xy=p.xz;
        if(qMode==11&&qMaterial.w>0.){
            ivec2 cell=ivec2(floor(xy+.5))+ivec2(int(qMaterial.w));
            if(texelFetch(Sampler0,qBase+ivec2(0,850)+cell,0).r<.5)discard;
        }
        vec2 grid=fract(xy*1.75)-.5;
        float noise=qNoise(floor(xy*1.75));
        vec2 ripple=grid-.24*vec2(sin(53.*noise),cos(73.*noise));
        float cycle=fract(time*1.7+noise*38.);
        float wave=(1.-cycle)*qBand(length(ripple)-cycle*.44,.011);
        float r=length(xy);
        float sun=sin(xy.x*36.+p.z*22.+cos(time+xy.x*7.)*2.);
        float grain=qNoise(floor(xy*89.))-.5;
        float f=pow(1.-max(0.,dot(eye,vec3(0.,1.,0.))),3.);
        if(qMode==3||qMode==11){
            vec3 n=normalize(vec3(.025*sin(xy.y*16.+time*1.6)+.022*sun+.024*wave,1.,.035*sin(xy.x*4.+xy.y*37.+time*2.4)+grain*.025));
            if(qMode==11)n=normalize(mix(vec3(0.,1.,0.),n,.36));
            vec3 refl=qProbe(p-vec3(0.,qMode==11?1.5:.71,0.),reflect(-eye,n));
            if(qMode==11)return mix(vec3(.024,.157,.214),refl,.50+.42*f)+.075*wave+vec3(.013,.023,.03)*(1.+sun);
            float glint=pow(max(0.,dot(reflect(-eye,n),normalize(vec3(.025,.28,-1.)))),105.);
            refl+=vec3(.24,.49,.58)*glint;
            return mix(vec3(.015,.155,.19),refl,.43+.45*f)+.12*wave+vec3(.04,.09,.085)*sun*.32;
        }
        vec2 unit=vec2(.94,1.28);
        vec2 tile=(xy+vec2(mod(floor(xy.y/unit.y),2.)*.47,0.))/unit;
        vec2 st=abs(fract(tile)-.5);
        float grout=smoothstep(.482,.5,max(st.x,st.y));
        vec3 c=vec3(.065,.134,.19)*(.67+qNoise(floor(tile))*.52)+grain*.042;
        c+=vec3(.09,.29,.36)*(.12+f)*(.86+.18*sun);
        c+=vec3(.99,.48,.12)*(.15+.85*f)*exp(-abs(abs(xy.x)-2.72+sun*.07)*1.84)*(.66+grain*.65);
        c=c*(1.-.76*grout)+wave*.064;
        float phi=atan(p.x,p.z);
        vec3 brass=vec3(.78,.51,.25);
        float ticks=step(.94,cos(phi*64.))*step(abs(r-4.86),.126);
        c=mix(c,brass,.86*max(max(qBand(r-5.39,.028),qBand(r-4.68,.029)),max(qBand(r-5.10,.012),ticks)));
        if(r>5.74)c+=qBand(abs(p.x)-2.73,.019)*brass;
        float occ=qOcclusion(xy,a);
        float wet=smoothstep(.2,.84,qGrain(xy*1.8)+.08*sun);
        float rr=mix(.61,.19,wet);
        vec2 groove=sign(fract(tile)-.5)*smoothstep(.466,.487,st);
        vec3 tileN=normalize(vec3(.024*grain-.15*groove.x,1.,.017*sun-.15*groove.y));
        vec3 glint=qShade(vec3(.031,.059,.073),tileN,eye,normalize(vec3(.13,.35,-1.)),vec3(.63,1.6,2.1),rr,.05);
        c=c*(.93-.22*wet)+.41*qFinish(glint)+vec3(.016,.048,.068)*wet*f;
        c*=1.-occ*.85;
        float ao=exp(-dot(xy,xy*vec2(.83,1.6)));
        c*=1.-.54*ao;
        c+=vec3(.045,.61,.68)*exp(-abs(r-3.15)*6.)*.24;
        c+=vec3(.39,1.,.97)*qBand(r-3.15,.018);
        if(qCol.a<2.&&a>12.&&a<91.){
            float line=abs(r-(a-12.)*.55);
            c+=vec3(.11,.81,.83)*exp(-line*3.1);
        }
        if(a>=48.&&a<68.&&abs(phi)<.824&&r<4.){
            float b=min(4.-r,(.824-abs(phi))*r);
            c+=vec3(1.,.27,.035)*(.23+.25*(a-48.)/20.+.77*exp(-b*20.));
        }
        if(qCol.a==0.&&a>67.&&a<92.){
            float rho=length(xy-vec2(1.55,2.1));
            c+=vec3(.32,.92,.89)*exp(-rho*1.23)*exp(-(a-68.)*.19)*1.7;
            c+=vec3(.54,1.,1.)*exp(-abs(rho-(a-68.)*.215)*17.)*(1.-smoothstep(68.,92.,a));
        }
        return c;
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
        if(qMode==2&&p.y>1.5&&abs(p.x)>6.0){
            base*=.91+.15*sin(p.y*2.);
            base+=vec3(.16,.08,.02)*pow(max(dot(n,eye),0.),3.);
        }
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
    }else{
        float grain=qNoise(floor((p.xy+p.zy*.55)*vec2(69.,145.)));
        vec2 uv=vec2(p.x+p.z,p.y);
        float streak=sin(uv.x*53.+sin(uv.y*1.4)*.7);
        c*=.68+.19*grain+.058*streak;
        c=mix(c,surface,.27+.19*metallic);
        c+=vec3(.18,.081,.024)*exp(-abs(p.y-4.7)*.43)*smoothstep(6.,9.,abs(p.x));
        if(qCol.a==2.)c+=vec3(.24,.023,.01)*(.6+.4*sin(uv.x*16.));
        float scan=max(0.,1.-abs(length(p)-(a-12.)*.55)*1.2);
        c+=vec3(.1,.73,.82)*scan;
        c=mix(c,vec3(.12,.267,.332),smoothstep(7.,32.,d)*.84);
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
