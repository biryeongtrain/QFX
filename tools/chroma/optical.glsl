// QFX 0.18. Only compiled for active optical scenes. Terrain depth remains authoritative.
uniform sampler2D OpticalSampler;
struct OpSolid {vec3 c;vec3 h;mat3 basis;int kind;vec3 albedo;};
OpSolid opLoad(int k){
    vec3 x=opAxis(k+8),y=opAxis(k+10);
    return OpSolid(opPoint(k+2),opPoint(k+5),mat3(x,y,normalize(cross(x,y))),opWord(k),vec3(opData(k+1))/255.);
}
int opReceiver=-1,opCount=0,opBeams=0;
float opEnd=0.;
vec3 opNormal=vec3(0.);
int opKind=-1;
float opSq(vec3 v){return dot(v,v);}
vec3 opInv(vec3 v){return (2.*step(vec3(0.),v)-1.)/max(abs(v),vec3(1.e-8));}
bool opClip(vec3 p,vec3 v,vec3 n,float delta,inout vec2 range,inout vec3 normal){
    float speed=dot(v,n),height=delta-dot(p,n);
    if(abs(speed)<1.e-7)return height>=0.;
    float t=height/speed;
    if(speed<0.){
        if(t>range.x){range.x=t;normal=n;}
    }else range.y=min(range.y,t);
    return range.x<range.y;
}
float opIntersect(OpSolid s,vec3 origin,vec3 dir,float end,out vec3 local,out vec3 n){
    vec3 p=(origin-s.c)*s.basis,v=dir*s.basis;
    float t;
    if(s.kind==2){
        float k=.5*s.h.x/s.h.z;
        vec2 range=vec2(0.,end);
        n=vec3(0.);
        if(!opClip(p,v,vec3(0,1,0),s.h.y,range,n)||
           !opClip(p,v,vec3(0,-1,0),s.h.y,range,n)||
           !opClip(p,v,vec3(0,0,-1),s.h.z,range,n)||
           !opClip(p,v,vec3(1,0,k),.5*s.h.x,range,n)||
           !opClip(p,v,vec3(-1,0,k),.5*s.h.x,range,n))return end;
        if(range.x<.001)return end;
        t=range.x;n=normalize(n);
    }else{
        vec3 inv=opInv(v),a=(-s.h-p)*inv,b=(s.h-p)*inv;
        vec3 nearT=min(a,b),farT=max(a,b);
        t=max(nearT.x,max(nearT.y,nearT.z));
        if(t<=.001||t>=end||t>=min(farT.x,min(farT.y,farT.z)))return end;
        n=-sign(v)*step(vec3(t),nearT);
    }
    local=p+v*t;
    return t;
}
// Opaque optical solids cast independently of the pose and terrain layers.
bool opBlocked(vec3 p,vec3 lamp){
    vec3 d=lamp-p;
    float dd=max(.000001,dot(d,d));
    for(int i=0;i<opCount;i++){
        if(i==opReceiver)continue;
        int k=4+i*13,kind=opWord(k);
        if(kind==2||kind==4)continue;
        vec3 off=p-opPoint(k+2),h=opPoint(k+5);
        vec3 gap=off+d*clamp(-dot(off,d)/dd,0.,1.);
        if(dot(gap,gap)>dot(h,h))continue;
        vec3 x=opAxis(k+8),y=opAxis(k+10);
        mat3 basis=mat3(x,y,cross(x,y));
        vec3 v=opInv(d*basis),q=off*basis;
        vec3 a=(-h-q)*v,b=(h-q)*v;
        vec3 lo=min(a,b),hi=max(a,b);
        float entry=max(lo.x,max(lo.y,lo.z)),leave=min(hi.x,min(hi.y,hi.z));
        if(entry<.9999&&leave>max(entry,.0001))return true;
    }
    return false;
}
float opLine(float d,float r){return 1.-smoothstep(r,r+.003,abs(d));}
float opInk(ivec2 v){
    if(any(lessThan(v,ivec2(0)))||any(greaterThanEqual(v,ivec2(48))))return 0.;
    return float((opWord(160+2*v.y+v.x/24)>>(v.x%24))&1);
}
float opNoise(vec2 p){return fract(52.982*fract(dot(p,vec2(.06711,.00584))));}
// The panel is a local +Z receiver. Its inlay uses exactly the server's target bits.
vec3 opPanel(vec2 st,vec3 base){
    ivec3 state=opData(2);
    bool complete=state.y!=0;
    bool marked=opReceiver+1==state.x;
    vec3 metal=mix(vec3(.98,.63,.27),vec3(.28,1.,.87),float(complete));
    vec3 light=vec3(.35,.89,1.);
    float r=length(st),a=atan(st.y,st.x);
    vec2 b=abs(st);
    float square=max(b.x,b.y);
    float angle=abs(fract(a*15.278875+.5)-.5);
    float minute=abs(fract(a*3.819719+.5)-.5);
    float rim=opLine(square-.976,.006)+.62*opLine(square-.944,.001);
    float ring=.6*opLine(r-.809,.002)+.47*opLine(r-.909,.002)+.76*opLine(r-.921,.003);
    float ticks=(1.-smoothstep(.035,.09,angle))*step(.858,r)*step(r,.9);
    ticks+=step(minute,.04)*step(.823,r)*step(r,.881);
    float corner=opLine(b.x+b.y-1.62,.003)*step(square,.96);
    corner+=opLine(abs(b.x-.828)+abs(b.y-.828)-.07,.005);
    float grain=opNoise(floor(st*512.))-.5;
    float stars=pow(opNoise(floor(st*121.)),90.);
    vec3 c=base*(.67+.037*cos(r*170.)+.085*grain+.058*cos(4.*a));
    c+=vec3(.19,.37,.55)*stars*step(r,.76);
    float spokes=opLine(abs(fract(a*1.90986+.5)-.5)*r,.001)*step(.16,r)*step(r,.72);
    c+=metal*(spokes*.068+opLine(r-.724,.001)*.22+opLine(r-.405,.001)*.14);
    vec2 orbit=vec2(r-.866,(fract(a*1.27324+.5)-.5)*.65);
    c+=metal*(opLine(length(orbit)-.027,.003)+.45*exp(-55.*length(orbit)));
    c+=metal*(rim*.8+ring*.78+ticks*.56+corner*.57);
    c+=vec3(.03,.066,.084)*exp(-18.*abs(r-.86));
    if(marked){
        vec2 grid=(st+1.)*24.-.5;
        ivec2 z=ivec2(floor(grid));
        vec2 f=fract(grid);
        float field=mix(mix(opInk(z),opInk(z+ivec2(1,0)),f.x),
                        mix(opInk(z+ivec2(0,1)),opInk(z+ivec2(1,1)),f.x),f.y);
        float t=smoothstep(.32,.68,field);
        float edge=1.-smoothstep(.045,.22,abs(field-.5));
        c=mix(c,vec3(.022,.021,.029)+metal*.037,t*.96);
        c+=metal*(edge*.99+t*(complete?.54:.09));
        c+=metal*exp(-6.5*abs(field-.5))*.32;
        float progress=step(fract(.25-a*.15915494+1.),float(state.b)/255.);
        c+=mix(light,metal,float(complete))*opLine(r-.785,.009)*(.1+.9*progress);
        c+=light*.17*exp(-58.*abs(r-.785))*progress;
    }
    return c;
}
vec3 opMaterial(OpSolid s,vec3 p,vec3 n,vec3 dir,vec3 behind){
    vec3 q=p/s.h;
    vec2 uv=abs(n.z)>.8?q.xy:abs(n.x)>.8?q.zy:q.xz;
    float side=max(abs(uv.x),abs(uv.y));
    if(s.kind==0&&s.h.y>1.5)uv.y=fract((uv.y+1.)*6.)*2.-1.;
    float rim=smoothstep(.875,.91,side);
    float fillet=opLine(side-.8,.008);
    if(s.kind==3&&n.z>.9)return opPanel(q.xy,s.albedo);
    vec3 ray=reflect(dir,opNormal);
    float sheen=pow(clamp(.5+.5*dot(ray,normalize(vec3(.5,.8,.3))),0.,1.),6.);
    float light=clamp(.45+.43*opNormal.y+.19*opNormal.x+.23*opNormal.z,.08,1.);
    vec3 gold=vec3(.96,.59,.23);
    vec3 alloy=gold*(.24+.7*light+.6*sheen+.11*sin(uv.x*18.+uv.y*8.));
    if(s.kind==4){
        float glow=exp(-6.*dot(uv,uv));
        float iris=opLine(length(uv)-.61,.035)+opLine(abs(uv.x)+abs(uv.y)-.85,.035);
        return mix(s.albedo*(.24+.85*iris+glow)+vec3(.77)*glow,alloy,rim);
    }
    if(s.kind==2){
        float line=opLine(abs(q.y)-.95,.025)+opLine(q.z+.95,.02)+opLine(q.z-.97,.02);
        return behind*.43+s.albedo*(.26+.46*sheen)+(.51+.16*step(0.,p.x))*line+vec3(.05,.11,.18);
    }
    if(s.kind==1&&abs(n.z)>.8){
        float stripe=pow(.5+.5*sin(ray.y*12.+3.*ray.x+uv.x*.4),6.);
        vec3 glass=mix(vec3(.026,.079,.155),vec3(.56,.85,.98),.6*stripe+.38*sheen);
        return mix(glass,alloy,rim)+vec3(.34,.63,.76)*fillet;
    }
    float inset=opLine(abs(uv.y)-.73,.016)+opLine(abs(uv.x)+abs(uv.y)*.42-.52,.027);
    return mix(s.albedo*(.34+.52*light)+vec3(.33,.5,.6)*sheen,alloy,rim)
        +alloy*(fillet+.53*inset)+vec3(.74,.98,1.)*opLine(length(uv)-.13,.04);
}
void opScene(inout vec3 c,inout vec3 p,vec2 uv,vec3 ray,float z){
    ivec3 h=opData(0);
    if(!opValid(h))return;
    opCount=h.g;
    ivec4 t=ivec4(texelFetch(OpticalSampler,clamp(ivec2(uv*vec2(128,72)),ivec2(0),ivec2(127,71)),0)*255.+.5);
    uint mask=uint(t.x|(t.y<<8));
    opBeams=t.z|(t.w<<8);
    vec3 dir=normalize(ray);
    opEnd=min(512.,z*length(ray));
    vec3 loc,norm;
    for(int i=0;i<12&&mask!=0u;i++){
        int id=chromaFirstBit(mask);
        mask&=mask-1u;
        OpSolid s=opLoad(4+id*13);
        vec3 vertex,n;
        float dist=opIntersect(s,eye,dir,opEnd,vertex,n);
        if(dist<opEnd){
            opEnd=dist;opReceiver=id;
            loc=vertex;norm=n;
        }
    }
    if(opReceiver<0)return;
    OpSolid s=opLoad(4+opReceiver*13);
    opKind=s.kind;
    opNormal=normalize(s.basis*norm);
    p=eye+dir*opEnd;
    c=opMaterial(s,loc,norm,dir,c);
}
vec3 opScatter(vec3 c,vec3 origin,vec3 dir,float end,uint mask){
    for(int i=0;i<16&&mask!=0u;i++){
        int k=256+8*chromaFirstBit(mask);
        mask&=mask-1u;
        vec3 a=opPoint(k)-origin,b=opPoint(k+3)-origin;
        vec2 tu=opRaySegment(a,b,dir,end+.005);
        vec3 segment=mix(a,b,tu.y);
        if(dot(segment,dir)>end+.036)continue;
        float radius=length(segment-dir*tu.x);
        if(radius>.55)continue;
        vec3 color=vec3(opData(k+6))/255.;
        float f=float(opWord(k+7))/4096.;
        float w=max(.008,tu.x*.00088);
        float line=1.-smoothstep(.009,.009+w,radius);
        float glow=exp(-20.*radius)*.71+exp(-7.8*radius)*.24;
        float tip=exp(-14.*min(length(a-dir*tu.x),length(b-dir*tu.x)));
        float spark=exp(-34.*abs(fract(tu.y-GameTime*720.+.5)-.5));
        c+=color*f*(1.12*line+glow+.95*tip+.43*glow*spark)+vec3(.53*line+.21*tip)*f;
    }
    return c;
}
vec3 opGlow(vec3 c,vec3 ray){
    float end=opEnd;
    if(opKind==2)end=min(end+length(opPoint(9+opReceiver*13))*2.,512.);
    return opScatter(c,eye,normalize(ray),end,uint(opBeams));
}
#ifdef TERRAIN
// One bounded reflection ray from the existing horizontal water receiver.
// The refracted beam tree is already resolved and clipped by the server.
vec3 opReflection(vec3 c,vec3 p,vec3 ray){
    ivec3 h=opData(0);
    if(!opValid(h))return c;
    float t=GameTime*1200.;
    vec2 ripple=vec2(sin(p.x*22.+p.z*11.+1.5*t),cos(p.z*32.-p.x*15.-t));
    vec3 dir=reflect(normalize(ray),normalize(vec3(.008*ripple.x,1.,.014*ripple.y)));
    float dist=40.;
    vec3 vertex,n;
    int id=-1;
    for(int i=0;i<h.g;i++){
        int k=4+i*13;
        vec3 rel=opPoint(k+2)-p;
        if(opSq(rel-dir*clamp(dot(rel,dir),0.,dist))>opSq(opPoint(k+5)))continue;
        OpSolid s=opLoad(k);
        vec3 q,m;
        float hit=opIntersect(s,p,dir,dist,q,m);
        if(hit<dist){id=i;dist=hit;vertex=q;n=m;}
    }
    if(id>=0){
        if((lampFlags&128)!=0&&opWord(1)==0x18fabc){
            vec3 offset=shadeOrigin();
            if(shadeWall(p+offset+vec3(0.,.025,0.),p+offset+dir*dist,float(chromaGrid(200).b)))return c;
        }
        OpSolid s=opLoad(4+id*13);
        opReceiver=id;opNormal=normalize(s.basis*n);
        vec3 reflection=opMaterial(s,vertex,n,dir,c);
        c=mix(c,reflection*vec3(.73,.83,.98),.78);
        opReceiver=-1;opNormal=vec3(0.);
        if(s.kind==2)dist+=2.*length(s.h);
    }
    vec3 streak=opScatter(vec3(0.),p,dir,dist,(1u<<uint(h.b))-1u);
    return c+.58*streak;
}
#endif
