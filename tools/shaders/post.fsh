#version 330
#extension GL_ARB_separate_shader_objects : require
// @mode
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
uniform sampler2D MainSampler;
#ifdef MODE_MERGE
uniform sampler2D LightSampler;
#endif
// @chroma
void main(){
#ifdef MODE_COPY
    fragColor=texelFetch(MainSampler,ivec2(gl_FragCoord.xy),0);return;
#endif
    vec2 uv=texCoord;
#if defined(ECLIPSE) || defined(HALF_FIELD)
    uv=chromaClean(uv);
    if(optics.w>.5 && gl_FragCoord.y<1. && gl_FragCoord.x<81.)uv.y+=1./float(textureSize(MainSampler,0).y);
#endif
    vec2 texel=1./vec2(textureSize(MainSampler,0));
    vec3 c=texture(MainSampler,uv).rgb;
#ifdef MODE_VERIFY
    // QA only. Two 24-bit fingerprints per row. Do not display isolated sprites.
    ivec2 px=ivec2(gl_FragCoord.xy);
    int w=textureSize(MainSampler,0).x,cols=max(1,w/128);
    int n=int(round(texelFetch(MainSampler,ivec2(123,0),0).b*255.));
    if(px.x<2*n&&px.y<16){
        int slot=px.x/2;
        ivec2 base=ivec2((slot%cols)*128,(19392+w-1)/w+(slot/cols)*3);
        uint h=2166136261u;
        for(int i=0;i<16;i++){
            int t=px.y*16+i;
            uvec3 rgb=uvec3(round(texelFetch(MainSampler,base+ivec2(t%128,t/128),0).rgb*255.));
            uint a=uint(round(texelFetch(MainSampler,base+ivec2(t/2,2),0)[t%2]*255.));
            if(px.x%2==0){
                h=(h^rgb.x)*16777619u;h=(h^rgb.y)*16777619u;h=(h^rgb.z)*16777619u;
            }else h=(h^a)*16777619u;
        }
        c=vec3((h>>16u)&255u,(h>>8u)&255u,h&255u)/255.;
    }else if(px.y<64)c=vec3(0.);
#endif
#ifdef MODE_PREFILTER
    vec3 b=vec3(0);
    for(int i=-1;i<=1;i+=2)for(int j=-1;j<=1;j+=2)
        b+=max(vec3(0.),texture(MainSampler,uv+vec2(i,j)*texel*2.4).rgb-.63);
    c=b*.6975;
#endif
#ifdef MODE_BRIGHT
    c*=1.67;
#endif
#if defined(MODE_BLURX) || defined(MODE_BLURY)
    #ifdef MODE_BLURX
    vec2 d=vec2(texel.x,0.);
    #else
    vec2 d=vec2(0.,texel.y);
    #endif
    // Pair the exact six texel weights on either side of the bloom kernel.
    // Input and output here are both 480x270 with bilinear sampling.
    c*=.2;
    c+=(texture(MainSampler,uv+d*1.48915989).rgb+texture(MainSampler,uv-d*1.48915989).rgb)*.1476;
    c+=(texture(MainSampler,uv+d*3.41886792).rgb+texture(MainSampler,uv-d*3.41886792).rgb)*.159;
    c+=(texture(MainSampler,uv+d*5.50963597).rgb+texture(MainSampler,uv-d*5.50963597).rgb)*.0934;
#endif
#ifdef MODE_MERGE
    vec4 field=texture(LightSampler,uv);
    vec3 l=field.rgb;
#ifdef HALF_FIELD
    if(any(notEqual(round(texelFetch(MainSampler,ivec2(0),0).rgb*255.),vec3(217.,127.,42.)))){
        fragColor=vec4(c,1.);return;
    }

    // Alpha above .5 denotes a water sample. Mix only away from water boundaries.
    if(field.a>.57){
        float coverage=clamp((field.a-.5)*2.,0.,1.);
        c=mix(c,field.rgb,coverage);
        l=vec3(0.);
    }else c*=mix(vec3(1.),vec3(.23,.29,.37),clamp(field.a*2.,0.,1.));
#endif
#if defined(ECLIPSE) || defined(HALF_FIELD)
#ifdef ECLIPSE
    if(beatMask!=0u){
#else
    if(lampFlags!=0){
#endif
        vec2 v=2.*uv-1.;
        float z=optics.y/max(1e-7,textureLod(DepthSampler,uv,0.).r+optics.x);
        vec3 p=eye+(center+axisU*v.x+axisV*v.y)*z;
        float wet=0.;
#ifdef HALF_FIELD
        if(abs(p.y+.19)<.05&&abs(p.x)>2.95&&dot(p.xz,p.xz)>32.)wet=1.;
#endif
        c=chromaShade(c,uv,p,wet);
    }
#endif
#ifdef ECLIPSE
    if(textureSize(LightSampler,0).x==1){fragColor=vec4(c,1.);return;}
    vec2 delta=uv-.5;
    c=mix(c,c*c*(3.-2.*c),.30)+l*vec3(.56,.40,.285)+.12*vec3(l.r,l.g,l.b);
    c*=1.-.86*dot(delta,delta);
    c+=vec3(.009,.006,.017);
#else
    vec3 glow=l+.46*vec3(l.r,l.g*.57,l.b*.67);
    c=mix(c,c*c*(3.-2.*c),.24);
    c=c+glow*.51;
    vec2 p=uv-.5;
    c*=1.-dot(p,p)*.82;
    c+=vec3(.006,.014,.028);
#endif
#endif
    fragColor=vec4(c,1.);
}
