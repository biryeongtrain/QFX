// Adapted from Chroma 26.3 shade.fsh © 2026 JagerMeistars (MIT).
// Reconstruct the visible receiver using the QFX camera, then visit its tile's lamps.
// Wave shapes, wet BRDF and terrain visibility are QFX-specific.
#ifdef ECLIPSE
layout(location=6) flat in uint beatMask;
#else
uniform sampler2D TileSampler;
#endif
uniform sampler2D DetailSampler;
const vec3 CH_LUMA=vec3(.2125,.7154,.0721);
vec3 chromaACES(vec3 x){
    return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);
}
float chromaCone(int shape,vec3 L,ivec3 param){
    if(shape==0)return 1.;
    if(shape==4)return smoothstep(0.,.25,L.y);
    float yaw=float(param.g)*.02454369261;
    float pitch=float(param.b)*.01231997119-1.570796327;
    vec3 axis=vec3(sin(yaw)*cos(pitch),-sin(pitch),cos(yaw)*cos(pitch));
    vec2 cone=shape==1?vec2(.96,.985):shape==3?vec2(.74,.88):vec2(.88,.95);
    return smoothstep(cone.x,cone.y,dot(-L,axis));
}
// Representative point on the actual front, evaluated at fractional animation time.
float chromaFront(inout vec3 lamp,vec3 receiver,float age,float radius,int shape,ivec3 param){
    vec2 d=receiver.xz-lamp.xz;
    float r=max(length(d),.001);
    float ring=radius*age/16.;
    float envelope=1.-smoothstep(.63,1.,age/16.);
#ifdef ECLIPSE
    if(shape>=16){
        int move=shape-16;
        float turn=float(param.g)*.02454369261;
        float c=cos(turn),s=sin(turn);
        vec2 x=mat2(c,s,-s,c)*d;
        float t=eProgress(age,move),beat=float(param.r);
        float width=move==11?.68:1.17;
        float scale=move==3?11.5:move==4?12.9:move==11?3.65:(move==1||move==9)?14.:21.4;
        if(move==15)scale=r<11.?8.:7.4;
        float delta=abs(eDistance(x,move)-t)*scale;
        float fade=(1.-smoothstep(0.,1.4,eLimit(x,move,beat)))*
            (1.-smoothstep(eTravel(move)-.5,eTravel(move)+4.,age));
        if(move==2)lamp.xz+=vec2(s,c)*(21.4*t);
        else {
            ring=move==4?21.4-12.9*t:move==15?(r<11.?8.*t:21.4-7.4*t):scale*t;
            lamp.xz+=d*(ring/r);
        }
        return fade*(1.-smoothstep(.05,width*2.45,delta));
    }
#endif
    lamp.xz+=d*(ring/r);
    return envelope*(1.-smoothstep(.04,2.4,abs(r-ring)));
}
// @occlusion
// @optics
#ifndef LOCAL_SHADOWS
// Legacy compositor for hosts with the earlier light-only wire format.
float chromaVisibility(vec3 p,vec3 toL,vec3 n){
    vec3 forward=normalize(cross(axisV,axisU));
    if(dot(forward,center)<0.)forward=-forward;
    vec3 origin=p+n*.085;
#ifdef TERRAIN
    ivec2 pages=ivec2(fieldWord(121),fieldWord(122));
#endif
    for(int i=1;i<=6;i++){
        vec3 a=origin+toL*(float(i)*.14);
#ifdef TERRAIN
        ivec3 b=ivec3(floor(a+vec3(24.,control.r==90.?-.1111:.022,24.)));
        if(all(greaterThanEqual(b,ivec3(0)))&&all(lessThan(b,ivec3(48,24,48)))){
            int code=material(b,pages);
            if(code>0 && code<192 && (headerWord(code*4+3)&1027)==0)return .24;
        }
#endif
        vec3 h=a-eye;
        float z=dot(h,forward);
        if(z<.15)continue;
        vec3 dev=h/z-center;
        vec2 uv=.5+.5*vec2(dot(dev,axisU)/dot(axisU,axisU),dot(dev,axisV)/dot(axisV,axisV));
        if(any(greaterThan(abs(uv-.5),vec2(.499))))continue;
        float d=optics.y/max(1e-7,textureLod(DepthSampler,uv,0.).r+optics.x);
        if(z-d>.11&&z-d<1.2)return .32;
    }
    return 1.;
}
#endif
#ifdef LOCAL_SHADOWS
float localFill=0.;
#endif
vec3 chromaShade(vec3 albedo,vec2 uv,vec3 pos,float wetness){
    vec3 dx=dFdx(pos),dy=dFdy(pos);
    if(lampFlags==0)return albedo;
#ifdef ECLIPSE
    uint mask=beatMask;
#else
    uvec4 bytes=uvec4(texelFetch(TileSampler,clamp(ivec2(uv*vec2(128,72)),ivec2(0),ivec2(127,71)),0)*255.+.5);
    uint mask=bytes.x|(bytes.y<<8u)|(bytes.z<<16u)|(bytes.w<<24u);
#endif
    if(mask==0u)return albedo;
    float vz=textureLod(DepthSampler,uv,0.).r;
#ifdef QFX_OPTICAL
    if(opReceiver<0)
#endif
#ifdef LOCAL_SHADOWS
    if(vz>=.9999||(vz<=.000001&&dot(recoveredNormal,recoveredNormal)<.5&&wetness<.5))return albedo;
#else
    if(vz>=.9999||vz<=.000001)return albedo;
#endif
    vec3 V=normalize(eye-pos);
    vec3 normal=cross(dx,dy);
    normal*=inversesqrt(max(1.e-14,dot(normal,normal)));
#ifdef LOCAL_SHADOWS
    if(dot(recoveredNormal,recoveredNormal)>.5)normal=normalize(recoveredNormal);
    if(wetness>.5&&vz<=.000001)normal=vec3(0.,1.,0.);
#endif
    if(dot(normal,V)<0.)normal=-normal;
#ifdef QFX_OPTICAL
    if(opReceiver>=0)normal=opNormal;
#endif
    vec3 geometric=normal;
    float wet=wetness;
#ifdef ECLIPSE
    // Puddles follow the flat, radial stone court. Exclude actors and the vertical walls.
    if(abs(pos.y-.016)<.045&&normal.y>.86 && dot(pos.xz,pos.xz)<480.){
        float f=sin(pos.x*1.38+pos.z*.54+1.4*sin(pos.z*1.46))+
                .56*cos(pos.x*2.57-pos.z*1.1)+.18*sin(pos.x*6.3+pos.z*8.);
        wet=.09+.9*smoothstep(-.31,.63,f);
    }
#endif
    float t=GameTime*1200.;
    float ripple=sin(pos.x*11.+pos.z*23.+t*1.9)+.52*sin(pos.z*43.-pos.x*15.-t);
    vec3 N=normalize(vec3(.017*sin(pos.x*27.+t),1.,.011*ripple));
    if(wet>.0)normal=normalize(mix(normal,N,wet));
    bool show=(lampFlags&64)!=0;
    if(show){
        vec3 tangent=normalize(cross(abs(normal.y)>.93?vec3(0.,0.,1.):vec3(0.,1.,0.),normal));
        vec3 bitangent=cross(normal,tangent);
        vec2 local=vec2(dot(pos,tangent),dot(pos,bitangent))*.62;
        vec2 detail=textureLod(DetailSampler,fract(local),0.).rg*2.-1.;
        normal=normalize(normal+(tangent*detail.x+bitangent*detail.y)*mix(.25,.06,wet));
    }
    vec3 radiance=vec3(0.),gloss=vec3(0.);
    float reachLum=0.;
#ifdef LOCAL_SHADOWS
    ivec3 grid=chromaGrid(200);
    bool shadows=(lampFlags&128)!=0;
    // A missing or culled table must never temporarily turn shadows off.
    if(shadows&&(grid.r!=201||grid.g>64||shadeWord(204)!=0x1738ad))return albedo;
    vec3 gridOffset=shadows?shadeOrigin():vec3(0.);
    vec3 start=pos+geometric*.021;
#else
    bool traced=false;
#endif
    for(int i=0;i<32&&mask!=0u;i++){
        int k=chromaFirstBit(mask);
        mask &= mask-1u;
        int address=1+k*6;
        ivec3 a=chromaWord(address+1),b=chromaWord(address+2),c=chromaWord(address+3);
        vec3 lamp=chromaPos(a,b,c);
        vec3 source=lamp;
        int shape=a.r;
        float radius=float(c.r)*.25;
        float envelope=1.;
        ivec3 param=chromaWord(address+5);
        if(shape>=5){
            ivec3 clock=chromaWord(address+4);
            float age=chromaAge(clock);
            if(shape==7){
                lamp+=(vec3(param)-128.)*.125*clamp(age/float(max(1,clock.r)),0.,1.);
            }else if(shape==5){
                float f=age/float(max(1,clock.r));
                envelope=(1.-smoothstep(.01,1.,f))*(.76+.24*exp(-f*8.));
                radius*=.62+.38*smoothstep(0.,.28,f);
            }else{
                envelope=chromaFront(lamp,pos,age,radius,shape,param);
                radius=4.15;
            }
        }
        if(envelope<.001)continue;
        vec3 toL=lamp-pos;
        if(dot(toL,toL)>radius*radius*2.41)continue;
        float dist=length(toL);
        vec3 L=toL/max(dist,1.e-4);
        float diff=max(dot(normal,L),0.);
        float fall=1.-smoothstep(.15,1.,dist/radius);
        vec3 col=vec3(chromaWord(address))/255.;
#ifndef ECLIPSE
        if(shape<=4){
            fall*=chromaCone(shape,L,param);
            envelope*=chromaSourceFlicker(shape,col,t);
        }
#endif
        float visibility=1.;
#ifdef LOCAL_SHADOWS
        if(fall<=0. && (wet<=0.||shape<=4))continue;
        if(shadows){
            // Direct lighting cannot cross the back of a solid face. Apply the
            // same visibility to all lobes, including grazing water reflections.
            if(wet<=0.&&dot(geometric,L)<=-.002)continue;
            if(shadeWall(start+gridOffset,lamp+gridOffset,float(grid.b)))continue;
            // A ring is emissive along its moving edge. Test the upstream path
            // as well, otherwise a front already beyond the wall would relight it.
            if(shape==6 && shadeWall(source+gridOffset,lamp+gridOffset,float(grid.b)))continue;
#ifdef QFX_OPTICAL
            if(opBlocked(start,lamp)||(shape==6&&opBlocked(source,lamp)))continue;
#endif
            visibility=shadeActors(start,lamp);
            if(visibility<.001)continue;
        }
#else
        if(show&&!traced&&fall>.015&&diff>.08){
            visibility=chromaVisibility(pos,toL,normal);traced=true;
        }
#endif
        float power=float(b.r)/63.*envelope;
        float surfaceWeight=fall*(.14+.86*diff)*power;
        radiance+=col*(surfaceWeight*visibility);
        reachLum+=min(dot(col,CH_LUMA)*surfaceWeight,1.)*visibility;
        vec3 halfDir=normalize(L+V);
        float spec=pow(max(dot(normal,halfDir),0.),28.);
        gloss+=col*(spec*fall*.31*power*visibility);
        if(wet>0.){
            vec3 reflected=reflect(-V,N);
            vec3 axis=normalize(vec3(toL.x,max(.08,toL.y),toL.z));
            float streak=dot(reflected,axis);
            float alignment=pow(max(0.,dot(reflected.xz/max(.0001,length(reflected.xz)),toL.xz/max(.0001,length(toL.xz)))),52.);
            float fresnel=pow(1.-clamp(V.y,0.,1.),2.);
            float response=pow(max(0.,streak),86.)*.9+alignment*.29;
            gloss+=col*wet*power*visibility*(.33+.67*fresnel)*(.83+.15*ripple)
                  *response*((shape<=4||shape==7)?fall:1.)*(1.-smoothstep(radius*.25,radius*1.55,dist));
        }
    }
    float lum=dot(radiance,CH_LUMA);
    if(lum<.0001)return min(vec3(1.),albedo+gloss);
    vec3 hue=radiance/lum;
    float reach=smoothstep(.0,.66,reachLum);
#ifdef LOCAL_SHADOWS
    localFill=reach;
#endif
    vec3 outc=(albedo+.019)*(1.+hue*1.64);
    vec3 perCh=chromaACES(outc);
    float lumIn=dot(outc,CH_LUMA);
    vec3 tone=mix(outc*(chromaACES(vec3(lumIn)).r/max(.0001,lumIn)),perCh,.63);
    // The following QFX grade has a cubic response. Never feed it super-white values.
    vec3 energy=mix(albedo,max(tone,albedo*.94),reach*.63)+gloss*.84+.045*radiance;
    vec3 shoulder=max(vec3(0.),energy-.79);
    return max(albedo,min(energy,vec3(.79))+.21*shoulder/(.21+shoulder));
}
