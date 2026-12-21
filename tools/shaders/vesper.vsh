// Vesper uses the same item batch as other QFX scenes. Rotation and motion data are
// read on the GPU. Flight mirrors the server clip in subframes, including the trail history.
mat2 vTurn(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}
vec3 vPosition(ivec2 texel){
    return (vec3(256*qRead(texel)+qRead(texel+ivec2(1,0)))-32768.)/2048.;
}
int vSource=-1,vGait=0;
float vFrame=0.,vBlend=1.;
void vSample(int bone,float frame,int move,out vec4 q,out vec3 d){
    ivec2 t=vPoseAt(bone,move,int(frame),vGait);
    vec4 q0=qRot(t),q1=qRot(t+ivec2(0,1));
    q=normalize(mix(q0,dot(q0,q1)<0.?-q1:q1,fract(frame)));
    d=mix(vPosition(t+ivec2(2,0)),vPosition(t+ivec2(2,1)),fract(frame));
}
void vBone(int bone,float frame,int move,inout vec3 x,inout vec3 n){
    ivec2 bind=qBase+ivec2(512+4*bone,0);
    vec4 q;vec3 d;vSample(bone,frame,move,q,d);
    if(vSource>=0){
        vec4 prev;vec3 pos;vSample(bone,vFrame,vSource,prev,pos);
        q=normalize(mix(prev,dot(prev,q)<0.?-q:q,vBlend));
        d=mix(pos,d,vBlend);
    }
    x=qSpin(q,x-vPosition(bind+ivec2(2,0)))+d;
    n=qSpin(q,n);
}
vec3 vCenter(int joint,int clip,float f){
    ivec2 at=vPoseAt(joint,clip,int(f),vGait)+ivec2(2,0);
    return mix(vPosition(at),vPosition(at+ivec2(0,1)),fract(f));
}
// Bound the 13 projected joints before rasterization. Include the entire penumbra
// and the preceding pose during an interrupt, even at the apex of a leap.
vec4 vBounds(int m,float angle,float age){
    float span=float(qRead(qBase+ivec2(512+m,980)).r);
    float f=min(119.99,120.*age/span);
    vec2 lo=vec2(64.),hi=vec2(-64.);
    mat2 rotation=vTurn(angle);
    for(int j=0;j<13;j++){
        vec3 p=vCenter(j,m,f);
        if(vSource>=0)p=mix(vCenter(j,vSource,vFrame),p,vBlend);
        vec2 center=rotation*p.xz+vec2(-.46,1.36)*max(0.,p.y);
        float r=(j<2?1.36:j==2?.82:(j==3||j==6)?.97:.6)+.12*abs(p.y)+.015;
        lo=min(lo,center-r);hi=max(hi,center+r);
    }
    return vec4(lo,hi);
}
float vFlight(int m,float t){
    if(m==0){
        if(t>=16.)return 1.;
        if(vGait>=32)return max(0.,t/16.);
        float u=clamp((t-1.8)/14.2,0.,1.),v=1.-u;
        return u*u*(2.1125-1.1125*u+1.45*v*v*v);
    }
    if(m==2)return smoothstep(28.,42.,t);
    if(m==3)return .18*smoothstep(21.,31.,t)+.82*smoothstep(24.,51.,t);
    if(m==9)return .34*smoothstep(17.,28.,t)+.28*smoothstep(36.,46.,t)+.38*smoothstep(53.,64.,t);
    if(m==1)return smoothstep(28.,42.,t);
    if(m==5)return smoothstep(30.,58.,t);
    return 0.;
}
void vVertex(int i,int k,vec3 origin,vec3 right,vec3 up,vec2 xy,ivec3 key,int word){
    int move=key.r>>4;
    float turn=0.;
    float time=GameTime*1200.;
    float age=mod(GameTime*24000.-float(word&32767)+24000.,24000.);
    if(age>23940.)age=0.;
    vec3 x=vec3(0.),n=vec3(0,1,0);
    float heat=float(word>>15);
    int oldFrame=0;
    vec2 travel=vec2(0.),startXZ=vec2(0.);
    if(qMode==16||qMode==18||qMode==25||qMode==22||qMode==21||qMode==24){
        // The virtual display is never recreated for a stride. A single metadata transaction
        // supplies the clip anchor in XZ, the motion tag in Y and the packed tint.
        vec3 camera=vec3(CameraBlockPos)-CameraOffset;
        vec3 anchor=origin+camera;
        vec2 base=round(anchor.xz*64.)/64.;
        startXZ=base;
        int signedTag=clamp(int(round((anchor.y-64.)*512.)),-1024,1023);
        bool linked=signedTag<0;
        int tag=linked?(~signedTag):signedTag;
        int dir=((key.r&15)<<3)|(word>>13);
        turn=float(dir)*.04908738521234;
        heat=float((word>>12)&1);
        age=mod(GameTime*24000.-float(word&255)+240.,240.);
        if(age>220.)age=0.;
        bool cut=move==6||move==7||move==12||move==13;
        int units=((tag&7)<<4)|((word>>8)&15);
        if(move==0)vGait=min(30,units)+(linked?32:0);
        if(!cut)travel=vec2(sin(turn),cos(turn))*(.25*float(units));
        origin=vec3(0.,64.,0.)-camera;
        if(qMode==21||qMode==24){
            vec2 center=base+travel*vFlight(move,eBeat(move,age));
            if(move==2)center=base;
            if(move==3)center+=vTurn(turn)*E_SLAM;
            if(move==4||move==12||move==15)center=vec2(0.);
            qEye.xz=center;origin.xz+=center;
        }else{
            if(cut){
                if(tag>0&&age<6.){
                    vSource=(word>>8)&15;
                    if(vSource==0){vGait=min(30,tag>>5)+(linked?32:0);tag&=31;}
                    oldFrame=vSource*201+tag;
                    vFrame=clamp(float(tag-1)*120./float(qRead(qBase+ivec2(512+vSource,980)).r),0.,119.999);
                    vBlend=smoothstep(0.,6.,age);
                }
            }else{
                if(linked&&move!=0&&age<8.){
                    // Enter the wind-up from the final loaded contact, never from idle.
                    vSource=0;vGait=30;vFrame=119.999;oldFrame=17;
                    vBlend=smoothstep(0.,8.,age);
                }
                int prev=tag>>3;
                float pivot=move==0?smoothstep(.35,5.2,age):smoothstep(0.,10.,age);
                turn=float(prev)+float(((dir-prev+64)&127)-64)*pivot;
                turn*=.04908738521234;
            }
            vec2 center=base+travel*vFlight(move,age);
            if(move==0&&dir!=(tag>>3)&&age<5.2){
                // Keep the world-space heel fixed on the loaded half of a pivot.
                vec2 heel=vec2(-.75,.13);
                float d=float(vGait&31)*.25*vFlight(0,age);
                vec2 planted=vTurn(float(tag>>3)*.04908738521234)*heel-vTurn(turn)*(heel-vec2(0.,d));
                float weight=(1.-smoothstep(1.95,5.2,age))*(1.-smoothstep(16.,18.3,length(base)));
                center=mix(center,base+planted,weight);
            }
            if(qMode==16)qUV=center;
            else origin.xz+=(qMode==22?base:center);
            qEye=-origin;
            // No surface of this rig reaches the near shell beyond this radius.
            if(qMode==25&&dot(origin.xz,origin.xz)>196.){gl_Position=vec4(2.);return;}
        }
    }
    qT=age;
    qMaterial=vec4(float(move),turn,heat,float(oldFrame+(vGait<<12)));
    if(qMode==24){
        // Reuse spare wave quads for short contact sparks. Launch in world space
        // from the historical position of the planted foot, rather than dragging it.
        if((move==0||move==2||move==3||move==9)&&i>=640){
            if(i>=864){gl_Position=vec4(2.);return;}
            int j=i-640;
            uint seed=uint(j+37)*0x9e3779b9u;
            float a=qR(seed),b=qR(seed+1u),c=qR(seed+2u);
            float birth=move==0?(j<112?6.:14.)+a*.48:move==2?28.+a*15.:
                move==3?(j<80?22.:51.)+a*2.:float(26+18*(j%3))+a*2.;
            float life=age-birth;
            if(life<0.||life>9.){gl_Position=vec4(2.);return;}
            float side=(j&1)==0?1.:-1.;
            vec2 back=vTurn(turn)*vec2(side*(.067+b*.18),-.12-.32*c);
            vec2 offset=vTurn(turn)*vec2(side*(.42+.47*a),-.24)+back*life;
            vec2 pos=startXZ+travel*vFlight(move,birth)+offset;
            if(move==0){
                if((vGait&31)<4){gl_Position=vec4(2.);return;}
                // Emit at the boot's fixed contact point, not the passing pelvis.
                float s=float(vGait&31)/30.;
                float heel=j<112?-.18+(vGait>=32?4.05:3.16)*s:.13+7.5*s;
                float lateral=j<112?.55:-.75;
                back=vTurn(turn)*vec2(side*(.12+.29*b),-.2-.51*c)*(.45+.55*s);
                pos=startXZ+vTurn(turn)*vec2(lateral+side*.22,heel+.17+.38*a)+back*life;
            }
            float h=life*(.18+.23*b-.045*life);
            if(move==0)h*=.27+.50*float(vGait&31)/30.;
            if(h<0.||dot(pos,pos)>459.){gl_Position=vec4(2.);return;}
            x=vec3(pos.x-qEye.x,.068+h,pos.y-qEye.z);
            vec3 slope=vec3(back.x,.18+.23*b-.09*life,back.y);
            float w=(.015+.032*c)*(1.-life*.068);
            if(move==0)w*=1.18;
            x+=w*(right*xy.x+up*xy.y)+slope*(w*7.*xy.y);
            qMode=20;
            qCol=vec4(mix(vec3(.31,.135,.074),vec3(1.,.54,.16),b*b)*(1.2-.1*life),1.);
            qP=x;qN=n;
            gl_Position=ProjMat*ModelViewMat*vec4(origin+x,1.);return;
        }
        if(move==0){gl_Position=vec4(2.);return;}
        float beat=eBeat(move,age),dt=age-beat,duration=eTravel(move);
        float u=eProgress(dt,move);
        if(dt<-.5||dt>duration+8.){gl_Position=vec4(2.,2.,2.,1.);return;}
        int j=i%640;
        if(i>=640&&move!=15){gl_Position=vec4(2.,2.,2.,1.);return;}
        bool chips=j>=256;
        float f=float(j%128)+float((k&1)^((j/128)&1));
        uint seed=uint(i+17)*0x9e3779b9u;
        float r0=qR(seed),r1=qR(seed+1u),r2=qR(seed+2u);
        float alpha=chips?r1:f/128.;
        float lift=0.,s=u;
        float size=move==11?.59:1.;
        if(chips){
            float delay=r0*duration*.88;
            lift=dt-delay;
            if(lift<0.||lift>8.+7.*r2){gl_Position=vec4(2.,2.,2.,1.);return;}
            s=eProgress(delay,move);
        }
        bool inner=move==15&&i>=640;
        float theta=alpha*6.2831853;
        if(move==1||move==9)theta=(alpha-.5)*2.42+(beat==46.?E_PI:0.);
        vec2 radial=vec2(sin(theta),cos(theta));
        float radius=s*21.4;
        if(move==1||move==9)radius=s*14.;
        if(move==3)radius=s*11.5;
        if(move==4)radius=21.4-12.9*s;
        if(move==11)radius=3.65*s;
        if(move==15)radius=inner?21.4-s*7.4:s*8.;
        vec2 plane=radial*radius;
        if(move==2){plane=vec2(5.2*(alpha-.5),radius);radial=vec2(0.,1.);}
        if(move==4||inner)radial=-radial;
        if(chips){
            float high=lift*((.34+.36*r2)-.047*lift)*size;
            if(high<0.){gl_Position=vec4(2.,2.,2.,1.);return;}
            x=vec3(plane.x,.096+high,plane.y);
            x.xz+=radial*lift*(.07+.16*qR(seed+3u));
            x.xz=vTurn(turn)*x.xz;
            float w=(.014+.074*r2*r2)*size;
            float slope=.39+.26*r2-.094*lift;
            x+=right*xy.x*w+up*xy.y*w+vec3(vTurn(turn)*radial*.24,slope).xzy*xy.y*w*6.;
            qCol=vec4(r2<.33?vec3(.15,.086,.067):mix(vec3(1.,.21,.025),vec3(1.,.88,.51),r0),1.);
            qMaterial.w=1.;
        }else{
            float fringe=.5+.19*sin(theta*23.+dt)+.16*cos(theta*39.-dt*.7)+.14*sin(theta*51.);
            float h=(.23+1.41*fringe)*size*(1.-.51*u);
            float v=qUV.y;
            x=vec3(plane.x,.064+h*v,plane.y);
            x.xz-=radial*(.53+.65*fringe)*v*size;
            x.xz=vTurn(turn)*x.xz;
            qUV.x=alpha;
        }
        qP=vec3(plane.x,dt,plane.y);qN=n;
        gl_Position=ProjMat*ModelViewMat*vec4(origin+x,1.);return;
    }else if(qMode==19||qMode==20){
        uint id=uint(i)*0x9e3779b9u+uint(word&32767);
        float a=qR(id),b=qR(id+1u),c=qR(id+2u),d=qR(id+3u);
        vec3 v;
        float scale;
        if(qMode==19){
            float drift=time*(.58+a*.53);
            v=vec3(mod(a*48.+drift*1.95+sin(time+b*13.),48.)-24.,
              mod(b*17.-drift+sin(1.4*time+27.*c)*.36,17.)-.6,
              (c-.5)*48.+sin(drift*.7+d*22.)*.58);
            float dist=length(v+origin);
            if(dist<1.1){gl_Position=vec4(2.);return;}
            scale=(.009+.020*d)*clamp(dist*.084,.35,1.5);
            qCol=vec4(a<.19+.17*heat?vec3(1.,.32+.42*b,.083):vec3(.74,.675,.62)*(.43+.66*b),d);
            v+=right*scale*xy.x+up*(scale*xy.y*(.32+abs(cos(time*3.+a*86.))))+right*(xy.y*scale*.69);
        }else if(key.r>=16){
            // A steel crescent, a low guard sweep, or a rising cantor bolt.
            // The swing begins at the actual attacker and follows their heading.
            if(key.r==255){gl_Position=vec4(2.);return;}
            vec3 camera=vec3(CameraBlockPos)-CameraOffset;
            vec3 anchor=origin+camera-vec3(0.,64.,0.);
            float stamp=round(anchor.x*64.)*128.+round(anchor.y*64.);
            float u=mod(GameTime*24000.-stamp+24000.,24000.)/8.;
            if(u>2995.)u=0.;
            int pos=word&32767;
            vec3 place=vec3(float(pos%177-88)*.25,64.+float(word>>15)*.90,float(pos/177-88)*.25);
            origin=place-camera;
            if(u>=1.||length(origin)<1.85){gl_Position=vec4(2.);return;}
            int code=key.r-16;
            int weapon=(code>>5)%3;
            float side=code>=96?1.:-1.;
            float edge=(float(i%48)+qUV.x)/48.;
            float along=clamp(1.45*u-edge*.51,0.,1.);
            float theta=(along-.5)*side*2.4;
            float thick=sin(3.14159*edge)*(1.-u*u);
            float width=(weapon==1?.142:.084)*thick;
            float dist=(weapon==1?1.75:2.32)+xy.y*width;
            v=vec3(sin(theta)*dist,1.42+(weapon==1?-.28:.61)*cos(3.14159*along),cos(theta)*dist);
            if(weapon==2){
                float spiral=edge*6.283+u*4.;
                v=vec3(.15*sin(spiral)+xy.y*width,1.22+.17*cos(spiral)+xy.y*width,.67+along*6.7);
            }
            v.xz=vTurn(float(code&31)*.19634954)*v.xz;
            vec3 ink=weapon==0?vec3(1.,.43,.11):(weapon==1?vec3(.56,.71,1.):vec3(.21,.92,.73));
            qCol=vec4(mix(ink,vec3(1.,.91,.73),.48*thick)*(.63+.44*thick),1.);
        }else if(key.r==12){
            if(length(origin)<1.65){gl_Position=vec4(2.,2.,2.,1.);return;}
            float s=fract(a+time*.42);
            float theta=12.56*s+3.14*float(i&1);
            float w=.26+.34*sin(3.14159*s);
            v=vec3(cos(theta)*w,1.82+2.45*s,sin(theta)*w);
            if(i<16)v=vec3(0.,3.81,0.)+right*(float((i/2)%4)-1.5)*.12+up*(i%2==0?.14:-.14);
            v+=right*xy.x*.029+up*xy.y*.086;
            qCol=vec4(.42,.86,1.,1.);
        }else if(key.r>=10){
            float u=age/32.;
            if(u>=1.){gl_Position=vec4(2.,2.,2.,1.);return;}
            float theta=6.28318*(float(i)/160.+u*.08);
            float rad=(key.r==10?8.:6.5)*(1.-pow(1.-u,3.));
            vec3 radial=vec3(cos(theta),0,sin(theta));
            v=radial*(rad+.031*xy.x)+vec3(0.,.14+a*1.15*u+.12*xy.y,0.);
            v+=vec3(-radial.z,0.,radial.x)*(.024*rad)*xy.y;
            qCol=vec4((key.r==10?vec3(.43,1.,.75):vec3(.63,.78,1.))*(1.-.72*u*u),1.);
        }else if(key.r>0){
            float u=age/13.;
            if(u>=1.){gl_Position=vec4(2.,2.,2.,1.);return;}
            float theta=float(key.r)*2.39;
            vec3 tangent=right*cos(theta)+up*sin(theta);
            vec3 ortho=up*cos(theta)-right*sin(theta);
            float ofs=(a-.5)*2.;
            v=normalize(vec3(qEye.x,.001,qEye.z))*1.14+vec3(0,2.88,0);
            v+=tangent*(ofs*(.54+u*1.8)+xy.x*.11)+ortho*(.35*ofs*ofs+.036*xy.y);
            if(i>64)v+=u*vec3((a-.5)*3.1,4.*c-1.5-2.*u,3.2*(d-.5));
            v+=right*xy.x*.021+up*xy.y*.024;
            qCol=vec4(mix(key.r<=3?vec3(1.,.39,.09):vec3(.35,.71,1.),vec3(1.,.96,.82),b)*(1.2-u*u),1.);
        }else{
            float span=13.+d*23.;
            float t=age-a*4.;
            if(t<0.||t>=span){gl_Position=vec4(2.,2.,2.,1.);return;}
            float angle=6.283185*c;
            float radius=(.07+.38*b)*t;
            v=vec3(sin(angle)*radius,max(.1,(.18+.49*d)*t-.022*t*t),cos(angle)*radius);
            scale=(.018+.076*c)*(1.-t/span);
            vec3 drift=vec3(sin(angle)*(.1+b),.52-.056*t,cos(angle)*(.1+b));
            v+=right*xy.x*scale+up*xy.y*scale+drift*xy.y*scale*3.7;
            qCol=vec4(mix(vec3(.96,.16,.04),vec3(1.,.91,.53),b),d);
        }
        x=v;
    }else if(qMode==22){
        // Sweep ribbon, using the pose of the actual bell rim in consecutive subframes.
        int section=i%80;
        float s=(float(section)+float((k&1)^((i/80)&1)))/80.;
        ivec3 timing=qRead(qBase+ivec2(512+move,980));
        float t=age-s*7.6;
        float distance=abs(age-float(timing.g));
        if(move==9)distance=min(distance,min(abs(age-46.),abs(age-64.)));
        if(move==10)distance=abs(age-clamp(round((age-40.)/20.),0.,3.)*20.-40.);
        if(distance>12.||t<0.){gl_Position=vec4(2.,2.,2.,1.);return;}
        float rim=qUV.y;
        x=vec3(-1.54,2.49-mix(2.47,4.59,rim),.42);
        if(i>=160)x+=vec3(mix(-.92,.92,rim),-.17*(1.-rim),0.);
        vBone(5,clamp(120.*t/float(timing.r),0.,119.999),move,x,n);
        x.xz=vTurn(turn)*x.xz+travel*vFlight(move,t);
        qUV.x=s;qCol=vec4(1.,.52,.12,distance);
    }else{
        ivec2 rec=qBase+ivec2((i%32)*16,136+i/32);
        x=(vec3(qRead(rec+ivec2(k,0))*256+qRead(rec+ivec2(4+k,0)))-32768.)/512.;
        n=(vec3(qRead(rec+ivec2(9,0)))-128.)/127.;
        ivec3 m=qRead(rec+ivec2(10,0));
        qCol=vec4(vec3(qRead(rec+ivec2(8,0)))/255.,float(m.r));
        if(qMode==16)qCol=vBounds(move,turn,age);
        if(qMode==21){
            // Tight emission bounds enclose the analytic masks, including the .23 line.
            // This matters particularly for four simultaneous seal pools and OIT passes.
            vec2 uv=x.xz/22.;
            if(move==6||move==7)x.xz=uv*3.3;
            if(move==11)x.xz=uv*3.96;
            if(move==3)x.xz=uv*11.8;
            if(move==2)x.xz=vTurn(turn)*(uv*vec2(2.90,11.0)+vec2(0.,10.7));
            if(move==1||move==9){
                float side=eBeat(move,age)==46.?-1.:1.;
                x.xz=vTurn(turn)*(uv*vec2(14.3,7.4)+vec2(0.,7.*side));
            }
        }
        if(qMode==15){origin=vec3(0.);x*=147.;}
        if(qMode==17){
            if(m.r>=20){x*=1.72;qCol.a-=10.;}
            if(m.r==2)x.x+=.12*sin(x.y*3.4+time*3.+x.z*1.6);
            if(m.r==8)x+=vec3(.21*sin(time+x.z),.49*cos(.8*time+x.x),.11*sin(time+x.y));
        }
        if(qMode==18||qMode==25){
            float span=float(qRead(qBase+ivec2(512+move,980)).r);
            float f=clamp(age*120./span,0.,119.999);
            vec3 xx=x,nn=n;
            vBone(m.g,f,move,x,n);
            if((m.g>=13&&m.g<16)||m.g==18){
                vBone(m.g+1,f,move,xx,nn);
                // Compute weights in bind space. Back faces reorder the corners.
                float by=(float(qRead(rec+ivec2(k,0)).y*256+qRead(rec+ivec2(k+4,0)).y)-32768.)/512.;
                float w=m.g==18?clamp((2.96-by)/1.245,0.,1.):clamp((5.08-by)*.87146-float(m.g-13),0.,1.);
                x=mix(x,xx,w);n=mix(n,nn,w);
            }
            if(m.r==2)x.z+=.045*sin(x.x*3.1+time*3.-x.y*2.9);
            x.xz=vTurn(turn)*x.xz;
            n.xz=vTurn(turn)*n.xz;
            qMaterial.w=f;
        }
        if(qMode==23){
            qMaterial.x=float(key.r);
            if(x.y>1.){
                // Keep the floor and contact radius fixed. Raise just the bell as the viewer enters the pool.
                x.y+=.103*sin(time*1.75+origin.x)+2.47*(1.-smoothstep(.95,4.5,length(origin.xz)));
                x.xz=vTurn(time*.79)*x.xz;
            }
        }
    }
    qP=x;qN=n;
    gl_Position=ProjMat*ModelViewMat*vec4(origin+x,1.);
}
