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
