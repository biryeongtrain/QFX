// Temporal source table. Position and time are relative to the QFX camera lens.
// RGB8 words avoid half-float rounding and survive the ordinary item pipeline.
// lens.vsh stores validity and the flag byte in a single flat component.
#define lampFlags (max(0,int(optics.w)-1))
ivec3 chromaWord(int i) {
    return ivec3(round(texelFetch(MainSampler,ivec2(2*i,textureSize(MainSampler,0).y-1),0).rgb*255.));
}
#ifdef LOCAL_SHADOWS
ivec3 chromaGrid(int i) {
    ivec2 s=textureSize(MainSampler,0);
    return ivec3(round(texelFetch(MainSampler,ivec2(2*(i%(s.x/2)),s.y-1-2*(i/(s.x/2))),0).rgb*255.));
}
#endif
int chromaLow(ivec3 v){return v.g*256+v.b;}
vec3 chromaPos(ivec3 a,ivec3 b,ivec3 c) {
    return (vec3(chromaLow(a),chromaLow(b),chromaLow(c))-32768.)/256.;
}
float chromaAge(ivec3 clock) {
    return mod(GameTime*24000.-float(chromaLow(clock))+24000.,24000.);
}
vec2 chromaClean(vec2 uv){
#ifdef QFX_OPTICAL
    vec2 extent=vec2(textureSize(MainSampler,0));
    float reserved=2.*ceil(17536./floor(extent.x*.5));
    uv.y-=max(0.,reserved+.5-(1.-uv.y)*extent.y*.125)/extent.y;
    return uv;
#endif
    if(lampFlags==0)return uv;
    vec2 size=vec2(textureSize(MainSampler,0));
    int count=lampFlags&63;
    float width=count>16?193.:count>4?97.:25.;
#ifdef LOCAL_SHADOWS
    ivec3 grid=chromaGrid(200);
    if(grid.r==201&&grid.g<=64&&all(equal(chromaGrid(204),ivec3(23,56,173)))){
        float rows=2.*ceil((768.+float(grid.g)*256.)/floor(size.x*.5));
        // Shift the outer border smoothly. A clamp would smear a horizontal band.
        float fromEdge=(1.-uv.y)*size.y;
        uv.y-=max(0.,rows+.5-fromEdge*.125)/size.y;
        return uv;
    }
#endif
    if(uv.x*size.x<width*2.+1.)uv.y=min(uv.y,1.-2.5/size.y);
    return uv;
}
