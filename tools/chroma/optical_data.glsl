// Dedicated upper table beyond the 64 Chroma shadow pages. One RGB8 word per slot.
ivec3 opData(int i){return chromaGrid(17152+i);}
int opWord(int i){ivec3 v=opData(i);return (v.r<<16)|(v.g<<8)|v.b;}
vec3 opPoint(int k){return (vec3(opWord(k),opWord(k+1),opWord(k+2))-8388608.)/4096.;}
vec3 opAxis(int k){return normalize(vec3(opData(k)*256+opData(k+1))-32768.);}
bool opValid(ivec3 h){return h.r==168&&h.g<=12&&h.b<=16&&opWord(1)==0x18fabc;}
// Closest approach of a finite camera ray to a finite beam.
vec2 opRaySegment(vec3 a,vec3 b,vec3 dir,float farT){
    vec3 e=b-a;
    float ee=max(dot(e,e),1.e-8);
    float de=dot(dir,e),ad=dot(a,dir),ae=dot(a,e);
    float u=clamp((ad*de-ae)/max(ee-de*de,1.e-8),0.,1.);
    float t=clamp(ad+u*de,0.,farT);
    u=clamp((de*t-ae)/ee,0.,1.);
    return vec2(clamp(ad+u*de,0.,farT),u);
}
