#version 330
#extension GL_ARB_separate_shader_objects : require
// QFX carrier entrypoint for the 26.3 item vertex format.
#include <minecraft:projection.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:light.glsl>
#include <minecraft:sample_lightmap.glsl>
#include <minecraft:fog.glsl>
layout(location=0) in vec3 Position;
layout(location=1) in vec4 Color;
layout(location=2) in vec2 UV0;
layout(location=3) in ivec2 UV1;
layout(location=4) in ivec2 UV2;
layout(location=6) in vec3 Normal;
layout(location=2) out vec4 baseLight;
layout(location=5) out vec2 baseUV;
#ifdef GLINT
layout(location=6) out vec2 sheenUV;
#ifdef GLINT_SPECIAL
layout(location=5) in vec2 UV3;
#endif
#endif
#ifndef OIT_ALPHA_ONLY
uniform sampler2D Sampler2;
uniform sampler2D Sampler1;
layout(location=0) out float fogRadial;
layout(location=1) out float fogHorizontal;
layout(location=3) out vec4 skyBlock;
layout(location=4) out vec4 overlay;
#endif
void main() {
    baseUV=UV0;
    baseLight=minecraft_mix_light(Light0_Direction,Light1_Direction,Normal,Color);
    gl_Position=ProjMat*(ModelViewMat*vec4(Position,1.));
#ifndef OIT_ALPHA_ONLY
    overlay=texelFetch(Sampler1,UV1,0);
    skyBlock=sample_lightmap(Sampler2,UV2);
    fogHorizontal=fog_cylindrical_distance(Position);
    fogRadial=fog_spherical_distance(Position);
#endif
#ifdef GLINT
    vec2 src=baseUV;
#ifdef GLINT_SPECIAL
    src=UV3;
#endif
    sheenUV=(TextureMat*vec4(src,0.,1.)).xy;
#endif
}
