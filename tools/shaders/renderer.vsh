
// QFX • Meridian | a texture-addressed mesh and animation palette
#include <minecraft:globals.glsl>
uniform sampler2D Sampler0;
layout(location=7) flat out int qMode;
layout(location=8) out vec3 qP;
layout(location=9) out vec3 qN;
layout(location=10) out vec4 qCol;
layout(location=11) flat out ivec2 qBase;
layout(location=12) flat out float qT;
layout(location=13) out vec2 qUV;
layout(location=14) flat out vec3 qEye;
layout(location=15) flat out vec4 qMaterial;
ivec3 qRead(ivec2 at){return ivec3(floor(texelFetch(Sampler0,at,0).rgb*255.0+0.5));}
vec3 qVector(ivec2 at){return (vec3(256*qRead(at)+qRead(at+ivec2(1,0)))-32768.0)/4096.0;}
int qBits(ivec2 at){ivec3 c=qRead(at);return c.r+(c.g<<8)+(c.b<<16);}
vec4 qRot(ivec2 at){
    int a=qBits(at),b=qBits(at+ivec2(1,0)),k=b>>21;
    vec3 s=(vec3(a&32767,(a>>15)|((b&63)<<9),(b>>6)&32767)/16383.5-1.0)*.70710678;
    float r=sqrt(max(0.,1.-dot(s,s)));
    return k==0?vec4(r,s):k==1?vec4(s.x,r,s.yz):k==2?vec4(s.xy,r,s.z):vec4(s,r);
}
vec3 qSpin(vec4 q,vec3 p){vec3 a=2.*cross(q.xyz,p);return p+q.w*a+cross(q.xyz,a);}
void qBone(int b,float t,inout vec3 p,inout vec3 n){
    float f=clamp(t*2.,0.,239.99);
    ivec2 bind=qBase+ivec2(b*4,240),at=bind+ivec2(0,1+int(f));
    vec4 a=qRot(at),c=qRot(at+ivec2(0,1));
    vec4 q=normalize(mix(a,dot(a,c)<0.?-c:c,fract(f)));
    vec3 dest=mix(qVector(at+ivec2(2,0)),qVector(at+ivec2(2,1)),fract(f));
    p=qSpin(q,p-qVector(bind+ivec2(2,0)))+dest;
    n=qSpin(q,n);
}
uint qHash(uint x){x=(x^(x>>16))*0x7feb352du;x=(x^(x>>15))*0x846ca68bu;return x^(x>>16);}
float qR(uint x){return float(qHash(x)&65535u)/65535.;}
// @library
void qVertex(){
    qMode=0;
    ivec2 pix=ivec2(UV0*vec2(textureSize(Sampler0,0)));
    // A rotated, point-UV swatch references the installed, animated game sprite.
    // 128 x 3 data pixels carry 16 x 16 RGBA with two 8-bit alpha samples per tail pixel.
    ivec3 token=ivec3(round(Color.rgb*255.));
    if(token.r==179&&token.g==77&&token.b<128&&all(lessThan(abs(fract(UV0*vec2(textureSize(Sampler0,0)))-.5),vec2(.08)))){
        int k=gl_VertexIndex&3;
        int width=int(ScreenSize.x*.5),cols=max(1,width/128);
        ivec2 start=ivec2(token.b%cols*128,(19392+width-1)/width+(token.b/cols)*3);
        vec2 point=vec2(start)+vec2(k>=2?128.:0.,(k==0||k==3)?3.:0.);
        gl_Position=vec4(point*4./ScreenSize-1.,.99999,1.);
        qMode=14;qBase=pix;
        qMaterial=vec4(point-vec2(start),0.,0.);
        qUV=point-vec2(start);
        return;
    }
    ivec3 id=qRead(pix);
    int k=id.r-228;
    if(k<0||k>3)return;
    ivec2 corner=ivec2(k&1,k>>1);
    ivec2 cell=pix-corner;
    ivec3 sig=qRead(cell+ivec2(2,0));
    if(sig.r!=94 || sig.b!=161 || sig.g<1 || sig.g>27)return;
    int i=(id.g<<8)|id.b;
    if(sig.g==14){gl_Position=vec4(2.,2.,2.,1.);return;}
    if(sig.g==28){
        int slot=i<449?200+i:i;
        int w=int(ScreenSize.x*.5);
        vec2 pixel=vec2(float(slot%w)+.5,ScreenSize.y*.5-float(slot/w)-.5);
        qMode=12;qCol=vec4(Color.rgb,1.);
        gl_Position=vec4((pixel+(vec2(corner)-.5)*vec2(1.,-1.))*4./ScreenSize-1.,.99999,1.);
        return;
    }
    // The opposite edge to the terrain pages. One opaque RGB word per quad.
    if(sig.g==27){
        if(i>=int(ScreenSize.x*.5)){gl_Position=vec4(2.);return;}
        qMode=12;qCol=vec4(Color.rgb,1.);
        vec2 pixel=vec2(float(i)+.5,ScreenSize.y*.5-.5)+(vec2(corner)-.5)*vec2(1.,-1.);
        gl_Position=vec4(pixel*4./ScreenSize-1.,.99999,1.);
        return;
    }
    if(sig.g==13){
        qMode=12;
        qCol=vec4(Color.rgb,1.);
        int w=int(ScreenSize.x*.5);
        vec2 p=vec2(float(i%w),float(i/w))+.5;
        vec2 halfPixel=(vec2(corner)-.5)*vec2(1.,-1.);
        gl_Position=vec4((p+halfPixel)*4./ScreenSize-1.,.99999,1.);
        return;
    }
    if(i>=8192)return;
    qMode=sig.g;
    qBase=cell-ivec2((i%128)*4,(i/128)*2);
    if(qMode==25)qBase.y-=68;
    qUV=vec2(corner);
    vec2 xy=(qUV*2.-1.)*vec2(1.,-1.);
    vec3 origin=Position;
    qEye=-origin;
    ivec3 key=ivec3(round(Color.rgb*255.));
    int word=(key.g<<8)|key.b;
    float age=mod(GameTime*24000.-float(word>>1)+24000.,24000.);
    qT=key.r>=251?float(word):mod(age,120.);
    if(qMode==8 && key.r==11)qT+=68.;
    vec3 p=vec3(0.),n=vec3(0,1,0);
    qCol=vec4(1.);
    mat3 v=mat3(ModelViewMat);
    vec3 right=vec3(v[0].x,v[1].x,v[2].x);
    vec3 up=vec3(v[0].y,v[1].y,v[2].y);
    if(qMode==26){
        // A fixed 16-tick wave. Radius is quantized to 1/8 block in the high byte.
        if(age>=16.){gl_Position=vec4(2.,2.,2.,1.);return;}
        float t=age/16.;
        float sector=float(i>>1)+float((i&1)==0?corner.x:1-corner.x);
        float a=sector*(6.2831853/64.);
        float r=max(.025,t*float(key.r)*.125-.56*(1.-qUV.y));
        p=vec3(r*cos(a),.045+.095*sin(3.14159265*qUV.y)*(1.-t),r*sin(a));
        qP=p;qT=t;
        gl_Position=ProjMat*ModelViewMat*vec4(origin+p,1.);
        return;
    }
    if(qMode>=15&&key.r==254&&word==65535){gl_Position=vec4(2.,2.,2.,1.);return;}
    if(qMode>=15){vVertex(i,k,origin,right,up,xy,key,word);return;}
    if(qMode==12){qLens(i,xy,key,age);return;}
    if(qMode==9){
        qSkin(i,k,key.r>=251?float(word):age,p,n);
        qMaterial.w=(key.r==251||key.r==15)?-1.:1.;
        if(key.r==13||key.r==14||key.r==253||key.r==252){
            qMode=10;
            p.xz+=qLightSlope(qT,(key.r==14||key.r==252)?-1.:1.)*max(0.,p.y);
            p.y=.034;
        }
    } else if(qMode<=5 || qMode==11){
        ivec2 rec=qBase+ivec2((i%32)*16,136+i/32);
        p=(vec3(qRead(rec+ivec2(k,0))*256+qRead(rec+ivec2(4+k,0)))-32768.)/512.;
        n=(vec3(qRead(rec+ivec2(9,0)))-128.)/127.;
        ivec3 m=qRead(rec+ivec2(10,0));
        qCol=vec4(vec3(qRead(rec+ivec2(8,0)))/255.,float(m.r));
        qMaterial=vec4(vec2(qRead(rec+ivec2(11,0)).yz)/255.,m.r==1?1.:0.,1.);
        if(qMode==11){
            p.xz*=float(key.g);
            qMaterial.w=float(key.b);
            qT=float(key.r);
        }
        if(key.r==253||key.r==6)qMaterial.w=-1.;
        if(qMode==1){origin=vec3(0.);p*=56.;}
        if(qMode==3)qT=float(key.r);
        if(qMode==4 && m.r!=4)qMode=2;
        if(qMode==4){
            int bits=key.r-32;
            qT=(bits&16)!=0?float(word):mod(age,120.);
            qCol.a=float(bits&3);
            int sun=(bits>>2)&3;
            qMaterial.w=sun==0?1.:sun==1?-1.:0.;
        }
        if(m.r==2)p.z+=.105*sin(p.y*2.2+p.x+GameTime*3600.);
        if(qMode==5){
            vec3 p2=p,n2=n;
            qBone(m.g,qT,p,n);
            float w=float(qRead(rec+ivec2(11,0)).r)/255.;
            if(w>0.){qBone(m.b,qT,p2,n2);p=mix(p,p2,w);n=normalize(mix(n,n2,w));}
        }
    }else if(qMode==6){
        if(qT<61.||qT>80.){gl_Position=vec4(2.,2.,2.,1.);return;}
        float back=(float(i/2)+float((i%2==1)?1-corner.x:corner.x))/64.;
        float s=qT-back*5.0;
        p=vec3(-.86,1.53,.42+mix(.34,2.578,qUV.y));
        qBone(10,s,p,n);
        qUV=vec2(back,qUV.y);
        qCol=vec4(.21,1.,.93,0.);
    }else if(qMode==7){
        uint seed=uint(i)*0x9e3779b9u+uint(word);
        float r=qR(seed),sec=GameTime*1200.;
        p=vec3((qR(seed+1u)-.5)*29.,mod(qR(seed+2u)*13.-sec*(12.+r*7.),13.),(qR(seed+3u)-.5)*30.);
        p.x+=.093*p.y;
        float d=length(p+origin);
        float width=clamp(.00092*d,.003,.015);
        if(d<1.4){gl_Position=vec4(2.,2.,2.,1.);return;}
        p+=right*xy.x*width+vec3(.093,1.,0.)*(.058+.097*r)*xy.y;
        qCol=vec4(mix(vec3(.12,.23,.3),vec3(.43,.59,.68),r),0.);
    }else{
        uint seed=263u+uint(i)*0x9e3779b9u;
        float dt=(qT-68.)*.05;
        float life=.23+qR(seed+1u)*.95;
        if(dt<0.||dt>=life){gl_Position=vec4(2.,2.,2.,1.);return;}
        float a=qR(seed+2u)*6.2831853;
        vec3 vel=vec3(cos(a)*(1.+6.*qR(seed+3u)),.55+7.*qR(seed+4u),sin(a)*(1.+5.*qR(seed+3u)));
        vec3 g=vec3(0.,-16.,0.);
        p=vel*dt+.5*g*dt*dt;
        if(p.y<0.){gl_Position=vec4(2.,2.,2.,1.);return;}
        float size=(.008+.023*qR(seed+7u))*(1.-dt/life);
        p+=right*xy.x*size+up*xy.y*size+xy.y*(vel+g*dt)*.014;
        qCol=vec4(mix(vec3(1.,.56,.16),vec3(.35,1.,1.),step(.67,qR(seed))),0.);
    }
    qP=p;qN=n;
    gl_Position=ProjMat*ModelViewMat*vec4(origin+p,1.);
}
// @entry
    qMaterial=vec4(0.);qP=vec3(0.);qN=vec3(0.,1.,0.);qCol=vec4(1.);qBase=ivec2(0);qT=0.;qUV=vec2(0.);qEye=vec3(0.);
#if !defined(GLINT)
    qVertex();
#endif
