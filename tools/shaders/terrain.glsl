// Payload: lens [0,80], header [96,955], 36 pages of 512 RGB words, then
// client-resolved swatches. The texture itself never crosses the network.
int fieldWord(int slot){
    int w=textureSize(MainSampler,0).x/2;
    ivec3 rgb=ivec3(round(texelFetch(MainSampler,2*ivec2(slot%w,slot/w),0).rgb*255.));
    return rgb.z+(rgb.y<<8)+(rgb.x<<16);
}
int headerWord(int i){return fieldWord(188+i);}
int material(ivec3 c,ivec2 masks){
    int page=(c.x>>3)+6*(c.z>>3);
    if(((masks[page/24]>>(page%24))&1)==0)return 0;
    int slot=960+page*512+(c.y/3)*64+(c.z&7)*8+(c.x&7);
    return (fieldWord(slot)>>((c.y%3)*8))&255;
}
int tileRows(int w){return (19392+w-1)/w;}
ivec2 tileBase(int slot,int w){
    int cols=max(1,w/128);
    return ivec2((slot%cols)*128,tileRows(w)+(slot/cols)*3);
}
vec4 tile(int slot,ivec2 tex){
    ivec2 base=tileBase(slot,textureSize(MainSampler,0).x/2);
    int j=tex.x+16*tex.y;
    vec3 rgb=texelFetch(MainSampler,2*(base+ivec2(j%128,j/128)),0).rgb;
    vec3 packedAlpha=texelFetch(MainSampler,2*(base+ivec2(j/2,2)),0).rgb;
    return vec4(rgb,packedAlpha[j&1]);
}
vec4 faceSample(int code,int flags,vec3 local,vec3 axis,vec3 dir){
    int major=axis.x>.5?0:(axis.y>.5?1:2);
    int desc=headerWord(code*4+major);
    bool negative=dir[major]>0.;
    if(negative)desc>>=12;
    vec2 uv=major==0?vec2(1.-local.z,1.-local.y):
            major==1?vec2(local.x,local.z):vec2(local.x,1.-local.y);
    if(negative){
        if(major==1)uv.y=1.-uv.y;
        else uv.x=1.-uv.x;
    }
    int rot=(desc>>7)&3;
    if(rot==1)uv=vec2(uv.y,1.-uv.x);
    if(rot==2)uv=1.-uv;
    if(rot==3)uv=vec2(1.-uv.y,uv.x);
    vec4 color=tile(desc&127,ivec2(clamp(floor(uv*16.),vec2(0.),vec2(15.))));
    if((desc&512)!=0)color.rgb*=texelFetch(MainSampler,ivec2(2*(124+((flags>>12)&63)),0),0).rgb;
    return color;
}
// Narrow geometry is intersected in its own voxel. For a connected pane,
// take the union of the post and arms rather than shading both surfaces.
float prism(vec3 o,vec3 inv,vec3 lo,vec3 hi,inout vec3 axis){
    vec3 a=(lo-o)*inv,b=(hi-o)*inv;
    vec3 t0=min(a,b),t1=max(a,b);
    float enter=max(t0.x,max(t0.y,t0.z)),exitT=min(t1.x,min(t1.y,t1.z));
    if(exitT<=max(enter,0.))return 1e6;
    axis=step(vec3(enter),t0);
    return enter;
}
float part(vec3 o,vec3 inv,int flags,inout vec3 axis){
    int shape=flags&3;
    if(shape<3)return prism(o,inv,vec3(0.,shape==2?.5:0.,0.),vec3(1.,shape==1?.5:1.,1.),axis);
    vec3 side=axis;
    float tx=prism(o,inv,vec3((flags&8)!=0?0.:.4375,0.,.4375),vec3((flags&4)!=0?1.:.5625,1.,.5625),axis);
    float tz=prism(o,inv,vec3(.4375,0.,(flags&32)!=0?0.:.4375),vec3(.5625,1.,(flags&16)!=0?1.:.5625),side);
    if(tz<tx)axis=side;
    return min(tx,tz);
}
vec4 terrainRay(vec3 p,vec3 dir,vec3 forward){
    if(dir.y<=.001)return vec4(0.);
    ivec2 masks=ivec2(fieldWord(121),fieldWord(122));
    if((masks.x|masks.y)==0)return vec4(0.);
    vec3 origin=p+vec3(24.,control.r==90.?-.1111:.022,24.);
    float t=max(.002,(.0002-origin.y)/dir.y);
    ivec3 cell=ivec3(floor(origin+dir*t));
    vec3 stepSign=step(vec3(0.),dir)*2.-1.;
    vec3 inv=1./max(abs(dir),vec3(.000001));
    vec3 edge=vec3(cell)+step(vec3(0.),dir);
    vec3 nextT=abs(edge-origin)*inv;
    vec3 axis=vec3(0.,1.,0.);
    vec4 sum=vec4(0.);
    int merged=0;
    bool behind=false;
    for(int k=0;k<60;k++){
        if(t>control.b||cell.y>=24||cell.y<0||min(cell.x,cell.z)<0||max(cell.x,cell.z)>=48)break;
        int code=material(cell,masks);
        if(code!=0&&code!=merged){
            int flags=code<192?headerWord(code*4+3):0;
            vec3 normal=axis;
            float dist=t;
            if((flags&3)!=0)dist=max(t,part(origin-vec3(cell),inv*stepSign,flags,normal));
            if(dist<=control.b){
                merged=(flags&1024)!=0?code:0;
                vec3 local=clamp(origin+dir*dist-vec3(cell),0.,1.);
                vec4 albedo=code<192?faceSample(code,flags,local,normal,dir):
                    vec4(texelFetch(MainSampler,ivec2(2*(124+code-192),0),0).rgb,1.);
                float light=max(dot(normal,vec3(.8,.5,.8)),float((flags>>6)&15)/15.);
                if(normal.z>.5)light=max(light,.86);
                vec3 reflected=albedo.rgb*light;
                // Only a first opaque surface can be replaced by a matching scene
                // sample. Substituting behind glass would apply its opacity twice.
                if(!behind&&albedo.a==1.){
                    vec3 proj=reproject((p+dir*dist)-eye,forward);
                    if(proj.z>.05&&all(lessThan(abs(proj.xy-.5),vec2(.498)))&&proj.y>.055){
                        float delta=abs(linearZ(proj.xy)-proj.z);
                        float confidence=(1.-smoothstep(.04,.11+.004*dist,delta))*smoothstep(.002,.024,.5-max(abs(proj.x-.5),abs(proj.y-.5)));
                        reflected=mix(reflected,textureLod(MainSampler,proj.xy,0.).rgb,confidence);
                    }
                }
                sum+=vec4(reflected,1.)*(albedo.a*(1.-sum.a));
                if(sum.a>=.999)return sum;
                behind=true;
            }else merged=0;
        }else if(code==0)merged=0;
        float d=min(nextT.x,min(nextT.y,nextT.z));
        axis=step(nextT,vec3(d));
        t=d;
        cell+=ivec3(axis*stepSign);
        nextT+=axis*inv;
    }
    return sum;
}
