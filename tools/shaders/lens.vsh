#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
// @mode
layout(location=0) out vec2 texCoord;
layout(location=1) flat out vec3 eye;
layout(location=2) flat out vec3 center;
layout(location=3) flat out vec3 axisU;
layout(location=4) flat out vec3 axisV;
layout(location=5) flat out vec4 optics;
#ifdef TERRAIN
layout(location=6) flat out vec3 control;
#endif
#ifdef ECLIPSE
layout(location=6) flat out uint beatMask;
#endif
uniform sampler2D MainSampler;
vec3 readPixel(int i){return round(texelFetch(MainSampler,ivec2(2*i,0),0).rgb*255.);}
float value(int i){return dot(readPixel(i),vec3(65536.,256.,1.))/8388608.-1.;}
vec3 triple(int i){return vec3(value(i),value(i+1),value(i+2));}
#ifdef CAST
uniform sampler2D CasterSampler;
// 24 vec4 slots cover 16 poses without exceeding the 32 varying limit.
layout(location=7) flat out uvec4 actors[16];
layout(location=23) flat out uvec4 directions[8];
float meta(int i){
    return dot(round(texelFetch(CasterSampler,ivec2(i,0),0).rgb*255.),vec3(65536.,256.,1.));
}
float lowWord(vec3 pixel){return pixel.g*256.+pixel.b;}
vec2 light(float t){return vec2(1.02+.18*sin(t*.052359878),-.55+.12*cos(t*.052359878));}
uint packPair(float a,float b){return uint(round(a))|(uint(round(b))<<16u);}
uint packLight(float t){
    vec2 slope=light(t)*32767.+vec2(0.,32768.);
    return packPair(slope.x,slope.y);
}
void pose(int i){
    int address=17+i*4;
    vec3 word=readPixel(address), a=readPixel(address+1);
    vec3 xyz=vec3(lowWord(a),lowWord(readPixel(address+2)),lowWord(readPixel(address+3)));
    int index=int(a.r)*6;
    float first=meta(index),frames=max(1.,meta(index+1)),span=max(.001,meta(index+2)*.02);
    vec3 bounds=vec3(meta(index+3),meta(index+4),meta(index+5));
    float start=lowWord(word);
    float age=word.r>=251.?start:mod(GameTime*24000.-floor(start*.5)+24000.,24000.);
    float time=fract(age/span)*frames;
    float frame=min(frames-1.,floor(time)),next=mod(frame+1.,frames);
    float signL=(word.r==6.||word.r==253.||word.r==15.||word.r==251.)?-1.:1.;
    uint clock=uint(first+frame)|(uint(first+next)<<10u)|(uint(round(fract(time)*2047.))<<20u);
    if(signL<0.)clock|=0x80000000u;
    actors[i]=uvec4(packPair(xyz.x,xyz.y),packPair(xyz.z,bounds.x),packPair(bounds.y,bounds.z),clock);
    uvec2 lights=uvec2(packLight(frame*span/frames),packLight(next*span/frames));
    if(i%2==0)directions[i/2].xy=lights;
    else directions[i/2].zw=lights;
}
#endif
void main(){
    vec2 uv=vec2((gl_VertexIndex<<1)&2,gl_VertexIndex&2);
    gl_Position=vec4(uv*2.-1.,0.,1.);
    texCoord=uv;
    eye=triple(1)*128.;
    center=triple(4)*8.;axisU=triple(7)*8.;axisV=triple(10)*8.;
    vec3 tag=readPixel(16);
    bool valid=all(equal(readPixel(0),vec3(217.,127.,42.)))&&tag.r==83.&&tag.b<=16.;
    ivec2 dims=textureSize(MainSampler,0);
    ivec3 head=ivec3(round(texelFetch(MainSampler,ivec2(0,dims.y-1),0).rgb*255.));
    int lampFlags=valid && head.r==199 && head.b==50 && (head.g&127)<97 && (head.g&63)<=32
              && (head.g&63)*12<dims.x ? head.g : 0;
#ifdef ECLIPSE
    // Arena attacks sweep entire tiles. Classify active beats once per screen triangle.
    beatMask=0u;
    for(int j=0;j<(lampFlags&63);j++){
        ivec3 clock=ivec3(round(texelFetch(MainSampler,ivec2(10+12*j,dims.y-1),0).rgb*255.));
        float age=mod(GameTime*24000.-float(clock.g*256+clock.b)+24000.,24000.);
        if(age<float(clock.r))beatMask|=1u<<uint(j);
    }
#endif
    // Leave room for gl_Position on drivers counting it in the vertex output budget.
    // Zero still means invalid. The other 256 values encode valid plus the full flag byte.
    optics=vec4(value(13),value(14),valid?tag.b:0.,valid?float(lampFlags+1):0.);
#ifdef TERRAIN
    control=readPixel(96);
#endif
#ifdef CAST
    for(int i=0;i<8;i++)directions[i]=uvec4(0);
    for(int i=0;i<16;i++){
        actors[i]=uvec4(0);
        if(float(i)<optics.z)pose(i);
    }
#endif
}
