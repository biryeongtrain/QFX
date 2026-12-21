#version 330
#extension GL_ARB_separate_shader_objects : require
// Non-carriers use the standard item inputs, fog, glint and OIT variants.
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:oit.glsl>
layout(location=2) in vec4 baseLight;
layout(location=5) in vec2 baseUV;
uniform sampler2D Sampler0;
#ifndef OIT_ALPHA_ONLY
layout(location=0) in float fogRadial;
layout(location=1) in float fogHorizontal;
layout(location=3) in vec4 skyBlock;
layout(location=4) in vec4 overlay;
layout(location=0) out vec4 fragColor;
#endif
#ifdef GLINT
uniform sampler2D GlintSampler;
layout(location=6) in vec2 sheenUV;
#endif
void main() {
    vec4 item=texture(Sampler0,baseUV);
#ifdef ALPHA_CUTOUT
    if(item.a<ALPHA_CUTOUT)discard;
#endif
    item*=ColorModulator*baseLight;
#ifdef GLINT
    item.a=max(GlintAlpha,item.a);
#endif
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z,item.a);
#else
    item=skyBlock*vec4(mix(overlay.rgb,item.rgb,overlay.a),item.a);
#ifdef GLINT
    vec3 sheen=texture(GlintSampler,sheenUV).rgb*GlintAlpha;
    item.rgb+=sheen*sheen;
#endif
    vec4 fog=FogColor;
#ifdef OIT_ACCUMULATE
    item=sampleColorForAccumulation(item);
    fog.rgb*=item.a;
#endif
    fragColor=apply_fog(item,fogRadial,fogHorizontal,FogEnvironmentalStart,
                       FogEnvironmentalEnd,FogRenderDistanceStart,FogRenderDistanceEnd,fog);
#endif
}
