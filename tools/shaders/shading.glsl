// Clip-space endpoint data comes from the same pose sampler as the visible actor.
vec3 qPoint(ivec2 ix) {
    return texelFetch(Sampler0,ix,0).rgb*vec3(5.2,5.6,4.4)+vec3(-3.55,0.,-.60);
}
vec3 qAnimatedEnd(int offset,float time){
    ivec2 start=qBase+ivec2(offset,210+int(time));
    vec3 a=qPoint(start);
    return mix(a,qPoint(start+ivec2(0,1)),fract(time));
}
float qOcclusion(vec2 p,float tick){
    if(qMaterial.w==0. || dot(p,p)>34.)return 0.;
    // Bound the penumbra of the body. The blade is the only long moving caster.
    float side=p.x*qMaterial.w;
    bool body=(side> -1.6 && side<4.45 && p.y*qMaterial.w<1.6);
    float t=min(239.999,tick*2.);
    vec2 slope=qMaterial.w*vec2(1.02+.18*sin(tick*.052359878),-.55+.12*cos(tick*.052359878));
    const float radii[8]=float[8](.48,.36,.31,.18,.21,.225,.225,.09);
    float maxShade=0.;
    for(int i=(body?0:7);i<8;i++){
        vec3 a=qAnimatedEnd(i*2,t),b=qAnimatedEnd(i*2+1,t);
        vec2 start=a.xz+slope*a.y,stop=b.xz+slope*b.y;
        vec2 v=stop-start;
        float k=clamp(dot(p-start,v)/max(.00001,dot(v,v)),0.,1.);
        float height=max(0.,mix(a.y,b.y,k));
        float penumbra=.028+.062*height;
        float shade=1.-smoothstep(radii[i]-penumbra,radii[i]+penumbra,length(start+k*v-p));
        maxShade=max(maxShade,shade*clamp(.94-height*.095,.33,.93));
    }
    return maxShade;
}
vec3 qFresnel(vec3 base,float u){
    float x=clamp(1.-u,0.,1.);float w=x*x;
    return base+(1.-base)*w*w*x;
}
vec3 qShade(vec3 base,vec3 n,vec3 v,vec3 l,vec3 flux,float rough,float metal){
    vec3 h=normalize(v+l);
    float nl=clamp(dot(n,l),0.,1.),nv=clamp(dot(n,v),.025,1.);
    float nh=max(dot(n,h),0.),vh=max(dot(v,h),0.);
    float a=rough*rough,a2=a*a;
    float denom=nh*nh*(a2-1.)+1.;
    float distribution=a2/max(.00008,QPI*denom*denom);
    float k=(1.+rough)*(1.+rough)*.125;
    float masking=1./max(.01,4.*(nl*(1.-k)+k)*(nv*(1.-k)+k));
    vec3 F=qFresnel(mix(vec3(.04),base,metal),vh);
    return flux*nl*((1.-F)*(1.-metal)*base/QPI+F*distribution*masking);
}
vec3 qFinish(vec3 x){
    return sqrt(max(vec3(0.),x/(1.+.72*x)));
}
float qGrain(vec2 p){
    vec2 cell=floor(p),st=fract(p);
    st=st*st*(3.-2.*st);
    return mix(mix(qNoise(cell),qNoise(cell+vec2(1,0)),st.x),
               mix(qNoise(cell+vec2(0,1)),qNoise(cell+1.),st.x),st.y);
}
