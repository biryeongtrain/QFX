#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;

// The ordinary screen blit interpolates colour. QFX words have discrete RGB bytes.
// In a resized target sample the centre of each two-pixel cell, never adjacent words.
void main(){
    vec2 source=vec2(textureSize(InSampler,0));
    vec2 target=round(1./max(fwidth(texCoord),vec2(.000001)));
    fragColor=texture(InSampler,texCoord);
    if(all(equal(source,target))||min(target.x,source.x)<256.)return;
    bool upper=texCoord.y>.5;
    vec2 p=vec2(texCoord.x,upper?1.-texCoord.y:texCoord.y)*target;
    if(p.y>2.*ceil((upper?17536.:19392.)/floor(target.x*.5))+
        (upper?0.:6.*ceil(128./floor(target.x/256.))))return;
    if(any(notEqual(ivec3(round(texelFetch(InSampler,ivec2(0),0).rgb*255.)),ivec3(217,127,42))))return;
    vec2 ratio=source/target;
    ivec3 tag=ivec3(round(texelFetch(InSampler,ivec2(vec2(33.,1.)*ratio),0).rgb*255.));
    if(tag.r!=83||tag.b>16)return;
    vec2 mid=2.*floor(p*.5)+1.;
    ivec2 q=ivec2(mid*ratio);
    if(upper)q.y=int(source.y)-1-q.y;
    fragColor=texelFetch(InSampler,clamp(q,ivec2(0),ivec2(source)-1),0);
}
