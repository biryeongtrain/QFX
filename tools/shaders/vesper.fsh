// Low-frequency turbulence is packed once. Terrain, fabric and metal add local detail.
const vec3 V_FIRE=vec3(1.,.244,.035);
const vec3 V_HOT=vec3(1.,.81,.42);
const vec3 V_SUN=vec3(.248,.436,-.865);
mat2 vTurn(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}
vec3 vField(vec2 uv){
    vec2 q=vec2(qBase)+vec2(704.5,400.5)+fract(uv)*254.98;
    return textureLod(Sampler0,q/vec2(textureSize(Sampler0,0)),0.).rgb;
}
float vLine(float d,float w){return 1.-smoothstep(w,w+max(.0001,fwidth(d)),abs(d));}
vec3 vDusk(vec3 ray,float heat,float time){
    float h=ray.y;
    if(h<.032)return vec3(.54,.407,.35);
    vec2 a=ray.xz/(max(.02,h)+.19);
    vec3 dust=vField(.065*a+vec2(.0018*time,0.));
    vec3 dust2=vField(a*.184+vec2(dust.x*.16-.0013*time,.048*dust.g));
    float nebula=clamp(dot(dust,vec3(.62,.17,.07))+dust2.y*.24,0.,1.);
    float d=length(ray-V_SUN);
    float ang=atan(ray.y-V_SUN.y,ray.x-V_SUN.x);
    float edge=abs(d-.157);
    float wisp=vField(vec2(ang*.48+time*.008,d*3.15-time*.026)).g;
    float flare=pow(max(0.,.98-.8*d),3.);
    vec3 sunset=mix(vec3(1.,.694,.426),vec3(.98,.26,.082),heat*.68);
    vec3 sky=mix(vec3(.755,.595,.488),vec3(.134,.104,.153),smoothstep(-.12,.82,h));
    float density=smoothstep(.26,.83,nebula+.11*sin(a.x*1.3+4.*dust.x));
    sky=mix(sky,vec3(.132,.113,.158),density*.86);
    sky+=sunset*(.105+.55*flare)*(.36+1.32*nebula);
    sky+=sunset*exp(-abs(h-.089)*8.)*.28;
    sky+=vec3(.97,.68,.49)*(.058+.115*dust.z)*(1.-smoothstep(.15,.62,h));
    vec3 c=mix(sky,sky*vec3(1.,.63,.54),heat*.62);
    float corona=exp(-edge*14.)*(.22+.85*wisp)+exp(-edge*114.)*1.3;
    float tufts=exp(-edge*(88.-48.*wisp))*(.5+.5*sin(ang*139.+wisp*5.+time));
    float rays=pow(max(0.,cos(ang*15.+wisp*1.6)),8.)*.11+.32*wisp;
    vec3 streak=mix(vec3(.99,.283,.074),V_HOT,exp(-edge*52.));
    c+=streak*(.84*corona+.87*tufts+rays*exp(-edge*7.8));
    c+=V_FIRE*exp(-edge*11.)*pow(max(.0,cos(ang*69.+wisp*2.8+time*.73)),6.)*.36;
    c+=V_FIRE*pow(max(0.,cos(ang*5.-time*.01)),8.)*exp(-edge*16.)*.66;
    c=mix(vec3(.026,.014,.025)+V_FIRE*.047*smoothstep(.066,.154,d),c,smoothstep(.153,.157,d+.003*(wisp-.5)));
    c+=vec3(1.,.87,.64)*vLine(d-.157+.0013*sin(ang*51.),.0024);
    float horizon=smoothstep(.033,.10,h);
    return mix(vec3(.54,.407,.35),c,horizon);
}
vec3 vReadPoint(int b,int move,float frame,int units){
    ivec2 t=vPoseAt(b,move,int(frame),units)+ivec2(2,0);
    vec3 a=texelFetch(Sampler0,t,0).rgb,b0=texelFetch(Sampler0,t+ivec2(1,0),0).rgb;
    vec3 c=texelFetch(Sampler0,t+ivec2(0,1),0).rgb,d=texelFetch(Sampler0,t+ivec2(1,1),0).rgb;
    return (mix(a*256.+b0,c*256.+d,fract(frame))*255.-32768.)/2048.;
}
float vCast(vec2 x,int move,float angle){
    if(any(lessThan(x,qCol.xy))||any(greaterThan(x,qCol.zw)))return 0.;
    float span=round(texelFetch(Sampler0,qBase+ivec2(512+move,980),0).r*255.);
    float f=min(119.99,120.*qT/max(1.,span));
    int gait=int(qMaterial.w)>>12;
    int packedPose=(int(qMaterial.w)&4095)-1;
    int oldMove=max(0,packedPose/201);
    float oldFrame=0.;
    if(packedPose>=0){
        float length0=round(texelFetch(Sampler0,qBase+ivec2(512+oldMove,980),0).r*255.);
        oldFrame=min(119.99,120.*float(packedPose%201)/length0);
    }
    float sum=0.;
    for(int i=0;i<13;i++){
        vec3 p=vReadPoint(i,move,f,gait);
        if(packedPose>=0)p=mix(vReadPoint(i,oldMove,oldFrame,gait),p,smoothstep(0.,packedPose==16?8.:6.,qT));
        vec2 p0=vTurn(angle)*p.xz+vec2(-.46,1.36)*max(.0,p.y);
        float r=i<2?1.36:i==2?.82:(i==3||i==6)?.97:.6;
        sum=max(sum,1.-smoothstep(r*.38,r+.12*abs(p.y),length(x-p0)));
    }
    return sum;
}
vec3 vStone(vec3 p,vec3 eye,float heat,float time){
    vec2 x=p.xz;
    float r=length(x);
    float a=atan(x.x,x.y);
    vec3 f=vField(.022*x+.37);
    vec3 g=vField(.163*x+.14*f.rr);
    float grain=qNoise(floor(x*64.));
    float bed=clamp(.62*f.r+.21*g.g+.27*f.b,0.,1.);
    float ash=smoothstep(.31,.67,bed+.09*sin(x.y*1.2+f.r*2.)+.21*smoothstep(14.,22.,r));
    float angle=a/6.283185+.5;
    float ring=floor(r/1.62);
    vec2 brick=vec2(fract(angle*max(8.,floor(ring*4.+4.))+.5*mod(ring,2.)),fract(r/1.62));
    float seam=min(min(brick.x,1.-brick.x),min(brick.y,1.-brick.y));
    float broken=1.-smoothstep(.007,.024,seam+g.b*.007);
    float edge=1.-smoothstep(.012,.056,seam);
    vec3 stone=mix(vec3(.071,.060,.078),vec3(.33,.28,.26),f.g*.48+g.r*.67);
    stone*=1.-.70*broken+.28*edge;
    vec3 c=mix(stone,vec3(.64,.58,.535)*(.39+.47*g.g+.24*f.g),ash);
    c+=.078*(grain-.51)+.048*(g.b-.5);
    float runes=vLine(r-20.7,.05)+vLine(r-20.45,.012)+vLine(r-6.55,.042)+vLine(r-6.79,.021);
    runes+=step(.95,cos(a*64.))*step(abs(r-6.71),.36);
    float scar=abs(f.g+.18*g.r-.593);
    float coal=exp(-scar*126.)*smoothstep(.39,.66,f.r);
    float vent=smoothstep(20.2,22.,r);
    c*=1.-.47*vent;
    c+=V_FIRE*(.5+heat)*(.48*coal+.21*exp(-scar*32.)*heat+vent*g.z*.51);
    c+=vec3(.73,.46,.24)*runes*max(.13,(1.-ash)*.65);
    float light=exp(-abs(x.x*.8+x.y*.18)*.35)*(.11+.11*heat)*(.32+g.g);
    c+=vec3(.99,.58,.30)*light;
    // Shallow irregular pools between stone rings. Retain the dark masonry and warning marks.
    float puddle=smoothstep(.45,.58,.56*f.g+.27*g.r+.17*f.b)*(1.-smoothstep(18.,21.,r));
    float fresnel=pow(1.-clamp(eye.y,0.,1.),3.);
    float rip=(g.r-f.g)*1.63;
    vec3 reflected=reflect(-eye,vec3(.012*(g.b-.5),1.,.011*rip));
    float halo=1.-smoothstep(.001,.021,abs(dot(reflected,V_SUN)-.9877));
    c=mix(c,c*.57+vec3(.039,.044,.064)*fresnel+V_HOT*(halo*.32+.018*rip)*fresnel,puddle*.76);
    c*=1.-.68*vCast(x-qUV,int(qMaterial.x),qMaterial.y);
    c*=1.-.38*exp(-length(x-qUV)*.72);
    float far=smoothstep(20.,59.,length(qEye-p));
    return mix(c,vec3(.56,.42,.35),far*.81);
}
vec3 vForged(vec3 p,vec3 eye,float heat,float time){
    // Non-overlapping depth and blend intervals. Never discard alternating pixels.
    vec3 delta=qEye-p;
    float range2=dot(delta,delta);
    if(qMode==25){
        if(range2>=9.||range2<=.7225)discard;
        qOpacity=smoothstep(.85,3.,sqrt(range2));
    }else if(range2<9.)discard;
    vec3 n=normalize(qN);float m=qCol.a;
    vec2 st=vec2(p.x+.43*p.z,p.y+.51*p.z);
    vec3 grit=vField(st*.13);
    float fine=qNoise(floor(st*96.));
    float damage=grit.g*.63+grit.b*.26+fine*.11;
    float rim=pow(clamp(1.-abs(dot(eye,n)),0.,1.),2.4);
    vec3 h=normalize(eye+normalize(vec3(-.45,.82,.65)));
    vec3 l=vec3(.94,.61,.383);
    float k=max(0.,dot(n,normalize(vec3(-.63,.8,.4))));
    float back=max(0.,dot(n,V_SUN));
    float contact=.64+.36*smoothstep(.0,.69,p.y);
    vec3 c=qCol.rgb*(.39+.48*k+.44*back)*(.56+.81*damage);
    if(m==2.){
        float threads=.5+.5*sin(p.y*154.+sin(p.x*7.));
        c*=.89+.15*threads;
        if(p.y<.94&&grit.r*.47+fine*.12>p.y*.52)discard;
    }else{
        vec3 spec=m==3.?vec3(1.,.64,.29):vec3(.59,.67,.84);
        float glint=pow(max(0.,dot(n,h)),m==3.?26.:15.);
        c+=spec*(glint*.74+rim*(.11+.24*k))*(.46+damage);
        c+=vec3(.25,.282,.38)*max(n.y*.41,0.);
        if(m==4.)c*=.55+.35*step(.48,fract(p.y*24.+sin(st.x*65.)*.20));
    }
    float veins=exp(-abs(grit.g+.16*grit.b-.57)*135.)*smoothstep(.35,.52,grit.r);
    c+=V_FIRE*(.25+heat*1.48)*(veins+.07*grit.r);
    c+=l*(rim*(.23+back*.81)+back*.24);
    c+=V_FIRE*exp(-length(p-vec3(0.,4.2,.73))*1.86)*(.32+.17*sin(time*5.));
    if(m==1.)c=qCol.rgb*(1.17+.22*sin(time*6.+p.y*3.))+.15*V_FIRE;
    if(qMaterial.x==13.&&qT>83.){
        float edge=clamp((qT-83.)/61.,0.,1.);
        float ash=grit.r*.78+fine*.22;
        if(ash<edge)discard;
        c+=V_FIRE*exp(-abs(ash-edge)*37.)*2.;
    }
    return c*contact;
}
vec3 vWave(){
    int m=int(qMaterial.x);
    vec2 world=qEye.xz+vTurn(qMaterial.y)*qP.xz;
    if(dot(world,world)>462.25)discard;
    float dt=qP.y;
    float age=qT;
    float beat=eBeat(m,age);
    float limit=eLimit(qP.xz,m,beat);
    float duration=eTravel(m);
    if(limit>.12||dt<0.)discard;
    if(qMaterial.w>.5)return qCol.rgb;
    float end=1.-smoothstep(duration-1.,duration+2.6,dt);
    float h=qUV.y;
    float brush=qNoise(vec2(floor(qUV.x*421.),floor(h*11.-dt)));
    float fold=sin(qUV.x*260.+dt*1.7)*.057+.049*cos(qUV.x*515.);
    float alpha=(1.-smoothstep(.12,.93,h+fold))*(.71+.45*brush)*end;
    qOpacity*=alpha;
    vec3 hot=mix(vec3(1.,.18,.03),vec3(1.,.91,.63),exp(-h*6.));
    return mix(hot,vec3(.37,.159,.087),smoothstep(.19,.88,h))*(.76+.5*brush);
}
vec3 vDanger(){
    vec2 world=qEye.xz+qP.xz;
    if(dot(world,world)>462.25)discard;
    vec2 x=vTurn(-qMaterial.y)*qP.xz;
    float r=length(x),a=atan(x.x,x.y);
    int m=int(qMaterial.x);
    bool seal=m==6||m==7;
    float until=seal?170.:eBeat(m,qT);
    float dt=qT-until;
    float duration=eTravel(m);
    float edge=eLimit(x,m,until);
    if(edge>.23||dt>duration+10.||(m==12&&r<18.9))discard;
    float span=m==10&&until>40.?8.:m==9&&until>28.?10.:until;
    float hold=clamp(1.+dt/max(1.,span),0.,1.);
    float line=vLine(edge,.058)+.6*vLine(edge+.21,.021);
    float ticks=step(.72,cos(a*48.))*step(-.45,edge);
    float wave=exp(-abs(edge+fract(-dt*.04)*3.)*7.);
    float pattern=.14+.14*hold+.09*wave+.08*ticks;
    vec3 glow=mix(vec3(.78,.097,.019),vec3(1.,.41,.06),hold);
    if(seal){
        glow=m==7?vec3(.37,1.,.72):vec3(.36,.77,1.);
        pattern=.24+.18*step(.93,cos(a*12.));
    }else if(duration>0.){
        float dist=eDistance(x,m);
        float ahead=dist-eProgress(dt,m);
        if(dt>=0.){
            // Two trailing ripples carry residual light while the centre clears.
            float crest=exp(-abs(ahead)*54.);
            float wake=exp(-abs(ahead+.102)*49.)+.55*exp(-abs(ahead+.22)*38.);
            float hot=clamp(1.23*crest+.49*wake,0.,1.);
            float etch=smoothstep(.35,.83,qNoise(floor(x*18.)));
            float after=exp(-abs(ahead)*5.)*etch;
            float fade=1.-smoothstep(duration,duration+7.,dt);
            float fill=mix(.034,.24,step(0.,ahead))+.16*after;
            qOpacity*=fade*(fill+hot+line*.52);
            return (mix(vec3(.74,.105,.021),V_HOT,hot)+V_FIRE*after*.45)*(1.+.24*hot)*fade;
        }
        // Dust pulls inward exactly once before the impact.
        float suction=exp(-abs(dist-clamp(-dt/10.,0.,1.))*73.)*smoothstep(-12.,-9.,dt);
        pattern+=.23*suction;
        glow+=V_HOT*suction*.39;
    }
    float fade=1.-smoothstep(3.,10.,dt);
    qOpacity*=max(pattern,line)*fade;
    return mix(glow*(.54+.41*hold+.25*wave),seal?glow:V_HOT,clamp(line+.18*ticks,0.,1.))*fade;
}
vec3 vSurface(){
    vec3 p=qP;vec3 eye=normalize(qEye-p);
    float t=GameTime*1200.,heat=qMaterial.z;
    if(qMode==15)return vDusk(normalize(p),heat,t);
    if(qMode==16)return vStone(p,eye,heat,t);
    if(qMode==18||qMode==25)return vForged(p,eye,heat,t);
    if((qMode==20||qMode==22||qMode==24)&&gl_FragCoord.w>1.25){
        qOpacity=smoothstep(.24,.8,1./gl_FragCoord.w);
    }
    if(qMode==19||qMode==20)return qCol.rgb;
    if(qMode==21)return vDanger();
    if(qMode==24)return vWave();
    if(qMode==22){
        float width=qUV.y;
        float streak=pow(max(0.,cos(width*33.+qUV.x*2.)),6.);
        float a=(1.-smoothstep(6.,12.,qCol.a))*(1.-qUV.x)*(.20+.83*width+.61*streak);
        if(width>.944&&qUV.x<.88)a+=.81*(1.-smoothstep(6.,12.,qCol.a));
        qOpacity*=a;
        return mix(V_FIRE,V_HOT,pow(width,6.))*(.84+.26*streak+.17*width);
    }
    if(qMode==23){
        vec3 light=qMaterial.x==1.?vec3(.49,1.,.7):vec3(.50,.87,1.);
        return qCol.a==1.?light:qCol.rgb*(.54+max(0.,dot(qN,V_SUN)))+.20*light;
    }
    float d=length(qEye-p);
    float detail=qNoise(floor(vec2(p.x+p.z*.61,p.y+p.z*.071)*15.));
    vec3 n=normalize(qN);
    vec3 col=qCol.rgb*(.31+.58*max(0.,dot(n,V_SUN))+.18*n.y+.15*detail);
    float dist=length(p.xz);
    float mat=qCol.a;
    float haze=.039+.48*smoothstep(15.,60.,dist)+.24*smoothstep(60.,101.,dist);
    if(mat>=9.&&mat<=14.){
        vec2 plane=vec2(dot(p.xz,normalize(vec2(n.z,-n.x)+vec2(.0002))),p.y);
        float band=floor(plane.y*2.6);
        float joint=fract(plane.x*1.13+.5*mod(band,2.));
        float mortar=step(.09,fract(plane.y*2.6))*step(.04,joint);
        float block=qNoise(vec2(floor(plane.x*1.13+.5*mod(band,2.)),band));
        col*=.62+.41*block+.28*mortar;
        col+=vec3(.063,.052,.048)*step(.929,fract(plane.y*2.6));
        float soot=qNoise(vec2(floor(plane.x*1.94),floor((plane.y+detail*.5)*.27)));
        col*=.86+.31*soot;
        if(mat==12.){
            float scales=fract(plane.y*4.8+.26*cos(plane.x*9.1));
            col*=.56+.58*scales;
            col+=vec3(.29,.191,.12)*max(.0,dot(n,V_SUN))*pow(scales,4.);
        }
        if((mat==11.||mat==9.)&&abs(n.y)<.27&&p.y>.35){
            vec2 wall=plane/vec2(1.42,3.);
            vec2 cell=floor(wall);
            vec2 uv=fract(wall);
            float xx=abs(uv.x-.5);
            float arch=max(xx-.235,max(.14-uv.y,uv.y-.88+xx*.48+xx*xx*1.89));
            float key=qNoise(cell+floor(n.xz*3.));
            if(arch<.058){
                float lit=step(.712-heat*.136,key);
                float height=clamp(.29+uv.y*.69+sin(t*3.+key*542.+p.y)*.052,0.,1.);
                vec3 pane=mix(vec3(.024,.013,.029),vec3(1.,.274+key*.26,.074)*height,lit);
                pane*=.25+.75*step(.023,xx)*step(.026,abs(uv.y-.63));
                col=arch<0.?pane:col*1.56;
            }
            if(uv.y>.944)col*=.46;
        }
        if(mat==14.){

            // Distance to the centre of a single face, independent of building orientation.
            vec2 rosette=(qUV-.5)*2.;
            float rr=length(rosette),a=atan(rosette.x,rosette.y);
            float spoke=abs(cos(a*8.+.37*sin(5.*rr)));
            float pane=step(.22,spoke)*step(.12,abs(sin(rr*12.6)));
            vec3 glass=mix(vec3(.59,.06,.04),vec3(1.,.59,.14),spoke);
            if(rr<.94)col=mix(vec3(.18,.104,.09),glass*(.65+.27*heat),pane);
        }
    }
    if(mat==2.)col+=vec3(.107,.027,.019)*(.31+.52*detail);
    if(mat==3.)col+=vec3(.22,.105,.031)*(.18+.78*detail);
    float strata=smoothstep(-2.,4.,p.y)*(1.-smoothstep(5.,16.,p.y));
    haze+=strata*(.052+.042*sin(p.x*.13+p.z*.17+t*.045));

    float plume=(1.-smoothstep(-1.7,2.,p.y))*.35;
    float light=pow(max(0.,dot(-eye,V_SUN)),5.);
    if(qCol.a==1.)col=V_HOT*(.91+.09*sin(3.*t+p.z));
    vec3 fog=mix(vec3(.50,.42,.423),vec3(.91,.485,.244),.28*heat+.68*light);
    return mix(col,fog,clamp(haze*.80+plume,.012,.87))+vec3(.50,.18,.057)*light*haze*haze;
}
