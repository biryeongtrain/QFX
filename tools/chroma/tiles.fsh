#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:globals.glsl>
// Adapted from JagerMeistars/Chroma 26.3 tile_masks.fsh (MIT).
// One bank, using the QFX world-space ray basis. No full-screen source scan.
layout(location=0) in vec2 texCoord;
layout(location=1) flat in vec3 eye;
layout(location=2) flat in vec3 center;
layout(location=3) flat in vec3 axisU;
layout(location=4) flat in vec3 axisV;
layout(location=5) flat in vec4 optics;
layout(location=0) out vec4 fragColor;
uniform sampler2D MainSampler;
// @records
vec4 encodeMask(uint value) {
    return vec4(float(value & 255u), float((value >> 8) & 255u),
                float((value >> 16) & 255u), float((value >> 24) & 255u)) / 255.0;
}
void main(){
    uint mask=0u;
    vec3 ray=center+(2.*texCoord.x-1.)*axisU+(2.*texCoord.y-1.)*axisV;
    vec3 v=normalize(ray);
    float pad=length(axisU)/128.+length(axisV)/72.;
    for(int k=0;k<(lampFlags&63);++k){
        int base=1+6*k;
        ivec3 clock=chromaWord(base+4);
        if(clock.r>0&&chromaAge(clock)>=float(clock.r))continue;
        ivec3 a=chromaWord(base+1),b=chromaWord(base+2),c=chromaWord(base+3);
        vec3 delta=chromaPos(a,b,c)-eye;
        if(a.r==7)delta+=(vec3(chromaWord(base+5))-128.)*.125*clamp(chromaAge(clock)/float(max(1,clock.r)),0.,1.);
        float along=max(dot(v,delta),0.);
        float radius=float(c.r)*.25+(a.r==6?4.5:0.)+.12+along*pad;
        vec3 nearest=delta-v*along;
        // Include glossy water's virtual image at grazing angles.
        if(dot(nearest,nearest)<=radius*radius || (v.y<0. && along>0.
            && abs(delta.x*v.z-delta.z*v.x)<radius))mask|=1u<<uint(k);
    }
    fragColor=encodeMask(mask);
}
