// One depth-tested camera receiver per fragment. Each lamp has its own visibility,
// including its specular lobe. All positions are relative to the lens anchor.
uniform sampler2D PoseSampler;
int shadeInt(ivec3 rgb){return (rgb.r<<16)|(rgb.g<<8)|rgb.b;}
int shadeWord(int slot){return shadeInt(chromaGrid(slot));}
vec3 shadeOrigin(){
    return (vec3(shadeWord(201),shadeWord(202),shadeWord(203))-8388608.)/4096.;
}
int shadeBits(float a,float b){
    int lo=clamp(int(floor(min(a,b))),0,23);
    int hi=clamp(int(floor(max(a,b))),0,23);
    return ((1<<(hi+1))-1)&~((1<<lo)-1);
}
// Amanatides-Woo traversal in columns. The interval in a column intersects every
// touched half-block, including a thin diagonal crossing or a vertical ray.
bool shadeWall(vec3 a,vec3 b,float highest){
    if(any(lessThan(min(a,b),vec3(0.)))||any(greaterThanEqual(max(a,b),vec3(112.,108.,112.))))return true;
    if(min(a.y,b.y)*2.>=highest)return false;
    vec3 lo=vec3(chromaGrid(205))*vec3(1.,.5,1.);
    vec3 hi=vec3(chromaGrid(206))*vec3(1.,.5,1.);
    if(all(greaterThanEqual(min(a,b),lo))&&all(lessThan(max(a,b),hi)))return false;
    a.y/=12.;b.y/=12.;
    vec3 d=b-a;
    vec3 forward=step(vec3(0.),d);
    ivec3 stride=ivec3(2.*forward-1.);
    vec3 inv=1./max(abs(d),vec3(1.e-8));
    ivec3 cell=ivec3(floor(a));
    vec3 t=(abs(vec3(cell)+forward-a))*inv;
    float at=0.;
    int previous=-1,entry=0;
    for(int i=0;i<112;i++){
        int page=(cell.x>>4)+7*(cell.z>>4)+49*cell.y;
        if(page!=previous){entry=shadeWord(208+page);previous=page;}
        int bits=entry;
        if((entry&0xffff00)==0x6ded00){
            int slot=entry&255;
            if(slot>=64)return true;
            bits=shadeWord(768+slot*256+(cell.z&15)*16+(cell.x&15));
        }
        float stop=min(1.,min(t.x,min(t.y,t.z)));
        if(bits!=0){
            float base=(a.y-float(cell.y))*24.;
            if((bits&shadeBits(base+d.y*24.*at,base+d.y*24.*stop))!=0)return true;
        }
        if(stop>=1.)return false;
        vec3 along=step(t,vec3(stop));
        cell+=ivec3(along)*stride;t+=along*inv;at=stop;
    }
    return true;
}
// A colour-only framebuffer resolve can leave the depth attachment cleared.
// Recover the first opaque receiver from the existing half-block shadow grid.
// Keep the camera's unnormalised ray: t is linearZ, not Euclidean distance.
vec3 recoveredNormal=vec3(0.);
float recoverDepth(vec3 ray,float original){
    if((lampFlags&128)==0 || texelFetch(DepthSampler,ivec2(2,0),0).r>.5)return original;
    ivec3 header=chromaGrid(200);
    if(header.r!=201||header.g>64||shadeWord(204)!=0x1738ad)return original;
    vec3 a=eye+shadeOrigin();
    if(any(lessThan(a,vec3(0.)))||any(greaterThanEqual(a,vec3(112.,108.,112.))))return original;
    // One x/z column stores 24 vertical half-blocks. Visit it once, even on
    // steep rays. The same bit range as shadeWall keeps both queries aligned.
    a.y/=12.;
    vec3 d=ray*vec3(1.,1./12.,1.);
    vec3 forward=step(vec3(0.),d);
    vec3 dir=forward*2.-1.;
    vec3 inv=1./max(abs(d),vec3(1.e-8));
    ivec3 cell=ivec3(floor(a));
    vec3 t=abs(vec3(cell)+forward-a)*inv;
    vec3 normal=vec3(0.);
    float at=0.;
    int previous=-1,entry=0;
    for(int i=0;i<72;i++){
        if(any(lessThan(cell,ivec3(0)))||any(greaterThanEqual(cell,ivec3(112,9,112))))break;
        int page=(cell.x>>4)+7*(cell.z>>4)+49*cell.y;
        if(page!=previous){entry=shadeWord(208+page);previous=page;}
        int bits=entry;
        if((entry&0xffff00)==0x6ded00){
            int slot=entry&255;
            if(slot>=header.g)break;
            bits=shadeWord(768+slot*256+(cell.z&15)*16+(cell.x&15));
        }
        float end=min(t.x,min(t.y,t.z));
        if(bits!=0){
            float base=(a.y-float(cell.y))*24.;
            float dy=d.y*24.;
            int hit=bits&shadeBits(base+dy*at,base+dy*end);
            if(hit!=0){
                int row=chromaFirstBit(uint(hit));
                if(dy<0.){
                    int high=int(floor(log2(float(hit))));
                    row=high-((1<<high)>hit?1:0);
                }
                float boundary=float(row)+(dy<0.?1.:0.);
                float vertical=(boundary-base)*dir.y*inv.y/24.;
                if(abs(dy)>.000001 && vertical>at){
                    at=vertical;normal=vec3(0.,-dir.y,0.);
                }
                if(at<.04||at>96.)break;
                recoveredNormal=normal;
                return at;
            }
        }
        if(end>96.)break;
        vec3 along=step(t,vec3(end));
        normal=-along*dir;
        cell+=ivec3(along*dir);
        t+=along*inv;
        at=end;
    }
    return original;
}
ivec3 posePixel(ivec2 xy){
    return ivec3(round(texelFetch(PoseSampler,xy,0).rgb*255.));
}
vec3 poseBound(ivec2 k){
    return (vec3(256*posePixel(k)+posePixel(k+ivec2(1,0)))-32768.)/256.;
}
// Bilinear texture reads interpolate XZ. Interpolate Y between adjacent channels.
float poseDistance(vec3 p,vec2 base,vec2 pixelSize){
    float h=clamp(p.y-.5,0.,30.999);
    int y=int(h),lane=y&3;
    vec2 st=(base+vec2(float(y>>2)*32.,0.)+clamp(p.xz,vec2(.5),vec2(31.5)))*pixelSize;
    vec4 a=textureLod(PoseSampler,st,0.);
    float next=a[(lane+1)&3];
    if(lane==3)next=textureLod(PoseSampler,st+vec2(32.*pixelSize.x,0.),0.).x;
    return mix(a[lane],next,fract(h))*4.;
}
// Intersect the segment with the bounds of the skinned pose, then march in local
// cell units. The widening cone softens only the area shadow, never a solid wall.
float shadePose(int frame,vec3 from,vec3 dir,vec3 invDir,float distanceToLight){
    ivec2 key=ivec2((frame&255)*4,frame>>8);
    vec3 lo=poseBound(key),hi=poseBound(key+ivec2(2,0));
    vec3 first=(lo-from)*invDir,last=(hi-from)*invDir;
    vec3 nearT=min(first,last),farT=max(first,last);
    vec3 scale=32./max(vec3(.0001),hi-lo);
    float rate=length(dir*scale);
    float bias=clamp(1.48/rate,.044,.32);
    float enter=max(bias,max(nearT.x,max(nearT.y,nearT.z)));
    float leave=min(distanceToLight-.035,min(farT.x,min(farT.y,farT.z)));
    if(leave<=enter)return 0.;
    vec3 o=(from+dir*enter-lo)*scale;
    vec3 d=dir*scale/rate;
    vec2 base=vec2((frame&15)*256,4+(frame>>4)*32);
    vec2 pixelSize=1./vec2(textureSize(PoseSampler,0));
    float at=0.,lastStep=(leave-enter)*rate;
    float occlusion=0.;
    for(int i=0;i<36;i++){
        float dist=poseDistance(o+d*at,base,pixelSize);
        float width=.46+1.05*(enter+at/rate)/distanceToLight;
        occlusion=max(occlusion,1.-smoothstep(.50,.50+width,dist));
        if(occlusion>.995||at>=lastStep)break;
        at=min(lastStep,at+max(.81,dist*.94-.18));
    }
    return occlusion;
}
// Closest points between the lamp segment and a vertical capsule. Only the
// visual host's explicitly authorised and tracked entities are present here.
float shadeBodies(vec3 p,vec3 dir,float dist){
    ivec3 tag=chromaGrid(650);
    if(tag.r!=213||tag.g!=23||tag.b>16)return 1.;
    float v=1.;
    for(int i=0;i<tag.b;i++){
        int k=651+i*3;
        ivec3 x=chromaGrid(k),y=chromaGrid(k+1),z=chromaGrid(k+2);
        vec3 c=(vec3(chromaLow(x),chromaLow(y),chromaLow(z))-32768.)/128.-p;
        float r=float(min(x.r,y.r))*.015625;
        float halfAxis=float(y.r)*.015625-r;
        float t=clamp(dot(c.xz,dir.xz)/max(1.e-7,dot(dir.xz,dir.xz)),0.,dist);
        vec3 q=c+vec3(0.,clamp(t*dir.y-c.y,-halfAxis,halfAxis),0.);
        t=clamp(dot(q,dir),.02,dist-.02);
        if(t<.10 && dot(q,dir)<.02)continue;
        float width=.018+.12*t/dist;
        v=min(v,smoothstep(r-width,r+width,length(q-dir*t)));
    }
    return v;
}
float shadeActors(vec3 p,vec3 lamp){
    vec3 delta=lamp-p;
    float dist=length(delta);
    if(dist<.08)return 1.;
    vec3 dir=delta/dist;
    vec3 invDir=(step(vec3(0.),dir)*2.-1.)/max(abs(dir),vec3(1.e-7));
    float visibility=shadeBodies(p,dir,dist);
    if(visibility<.001||optics.z<.5)return visibility;
    for(int i=0;i<16;i++){
        if(i>=int(optics.z))break;
        uvec4 a=actors[i];
        vec3 offset=(vec3(a.x&65535u,a.x>>16u,a.y&65535u)-32768.)/255.;
        vec3 local=p-offset;
        vec3 shape=vec3(a.y>>16u,a.z&65535u,a.z>>16u)*.125;
        if(min(local.y,local.y+delta.y)>shape.z-shape.y || max(local.y,local.y+delta.y)< -shape.y)continue;
        vec2 closest=local.xz+delta.xz*clamp(-dot(local.xz,delta.xz)/max(.0001,dot(delta.xz,delta.xz)),0.,1.);
        if(dot(closest,closest)>2.*shape.x*shape.x)continue;
        float mixFrame=float((a.w>>20u)&2047u)/2047.;
        float left=shadePose(int(a.w&1023u),local,dir,invDir,dist);
        float right=mixFrame<.002?left:shadePose(int((a.w>>10u)&1023u),local,dir,invDir,dist);
        visibility=min(visibility,1.-mix(left,right,mixFrame));
        if(visibility<.001)return 0.;
    }
    return visibility;
}
