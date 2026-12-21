#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
layout(location=0) in vec2 texCoord;
layout(location=1) flat in vec3 eye;
layout(location=2) flat in vec3 center;
layout(location=3) flat in vec3 axisU;
layout(location=4) flat in vec3 axisV;
layout(location=5) flat in vec4 optics;
layout(location=0) out vec4 fragColor;
uniform sampler2D MainSampler;
#define LOCAL_SHADOWS
// @records
// @optical_data
void main(){
    fragColor=vec4(0.);
    ivec3 h=opData(0);
    if(optics.w<.5||!opValid(h))return;
    vec3 v=normalize(center+axisU*(2.*texCoord.x-1.)+axisV*(2.*texCoord.y-1.));
    float pad=length(axisU)/128.+length(axisV)/72.;
    int objects=0,beams=0;
    for(int i=0;i<h.g;i++){
        int k=4+13*i;
        vec3 p=opPoint(k+2)-eye;
        float extent=length(opPoint(k+5));
        vec3 d=p-v*max(0.,dot(p,v));
        float r=extent+pad*(length(p)+extent)+.04;
        if(dot(d,d)<r*r)objects|=1<<i;
    }
    for(int i=0;i<h.b;i++){
        int k=256+8*i;
        vec3 a=opPoint(k)-eye,b=opPoint(k+3)-eye;
        vec2 tu=opRaySegment(a,b,v,512.);
        vec3 d=mix(a,b,tu.y)-v*tu.x;
        float r=.57+pad*max(length(a),length(b));
        if(dot(d,d)<r*r)beams|=1<<i;
    }
    fragColor=vec4(objects&255,objects>>8,beams&255,beams>>8)/255.;
}
