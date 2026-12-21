#version 330
#extension GL_ARB_separate_shader_objects : require

// minigame-lib (26.3): vanilla core/text.fsh + RGBMapUtils decode + ShaderFX effects + animated emoji.
// Generated at pack build time by ShaderFX RPHandler (imports and effect cases are inserted below).

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#endif

#include <minecraft:globals.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

layout(location = 4) flat in int effectId;
layout(location = 5) flat in int frames;
layout(location = 6) flat in int fps;
layout(location = 7) flat in float frameheight;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

//%IMPORTS%

#include <minecraft:minigamelib_rgbmap.glsl>

vec4 calculateFinalColor(vec4 color) {
#ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
#endif

#if !defined(IS_SEE_THROUGH) && !defined(IS_GUI)
#ifdef OIT_ACCUMULATE
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
#else
    vec4 fogColor = FogColor;
#endif
    color = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
#endif
    return color;
}

#ifdef IS_SEE_THROUGH
layout(location = 8) flat in int qfxPages;
bool qfxReserved() {
    int width = max(1, int(ScreenSize.x) / 2);
    int tiles = (qfxPages & 255) - 2;
    int pages = (qfxPages >> 8) - 2;
    if (tiles == -1 && gl_FragCoord.y < 2.0 && gl_FragCoord.x < 162.0) return true;
    if (tiles >= 0) {
        int cols = max(1, width / 128);
        int rows = (19392 + width - 1) / width + 3 * ((tiles + cols - 1) / cols);
        if (gl_FragCoord.y < float(rows * 2)) return true;
    }
    if (pages == -1) return ScreenSize.y - gl_FragCoord.y < 2.0 && gl_FragCoord.x < 386.0;
    int words = 768 + 256 * pages;
    return pages >= 0 && ScreenSize.y - gl_FragCoord.y < float(2 * ((words + width - 1) / width));
}
#endif
void main() {
#ifdef IS_SEE_THROUGH
    if (qfxPages != 0 && qfxReserved()) discard;
#endif
#ifdef IS_GRAYSCALE
    vec4 texColor = texture(Sampler0, texCoord0).rrrr;
#else
    vec4 texColor = texture(Sampler0, texCoord0);
#endif
    vec4 color = texColor * vertexColor * ColorModulator;

#ifndef IS_GRAYSCALE
    color = rgbmap_decode(color);
#endif

    vec2 centerUV = gl_FragCoord.xy / ScreenSize - 0.5;
    float ratio = ScreenSize.y / ScreenSize.x;

    if (effectId != 0) {
        switch (effectId) {
//%CASES%
        }
    }

    // animated emoji
    if (frames > 1) {
        int frameI = int(mod(floor(GameTime * 1000.0 * float(fps)), float(frames - 1)));
        float ty = texCoord0.y * 256.0;
        if (ty > frameheight)
            discard;
        color = texture(Sampler0, texCoord0 + vec2(0.0, frameheight / 256.0 * float(frameI + 1))) * vertexColor * ColorModulator;
    }

    if (color.a < 0.1) {
        discard;
    }

#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
#else
    fragColor = calculateFinalColor(color);
#endif
}
