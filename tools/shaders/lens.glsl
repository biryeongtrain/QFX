// One row of 2x2 near-plane words, consumed and removed by the matching post pass.
// A camera basis captured during item submission also follows FOV and head movement.
vec3 qPackFloat(float x,float span) {
    int k=int(clamp(round(x*(8388608./span))+8388608.,0.,16777215.));
    return vec3(k>>16,(k>>8)&255,k&255)/255.;
}
void qLens(int i,vec2 xy,ivec3 key,float age) {
    vec4 origin=inverse(ModelViewMat)*vec4(0.,0.,0.,1.);
    mat3 inv=mat3(inverse(ModelViewMat));
    float bias=ProjMat[2].z>.5?.5:1.;
    vec3 data=vec3(key)/255.;
    if(i==0)data=vec3(217.,127.,42.)/255.;
    if(i>=1 && i<=3)data=qPackFloat((origin.xyz-Position)[i-1],128.);
    if(i>=4 && i<=12){
        vec3 ray=(i<7)?vec3(ProjMat[2].x/ProjMat[0].x,ProjMat[2].y/ProjMat[1].y,-1.):
                 (i<10)?vec3(1./ProjMat[0].x,0.,0.):vec3(0.,1./ProjMat[1].y,0.);
        data=qPackFloat((inv*ray)[(i-4)%3],8.);
    }
    if(i==13)data=qPackFloat((1.+ProjMat[2].z)*bias-1.,1.);
    if(i==14)data=qPackFloat(ProjMat[3].z*bias,1.);
    if(i==15)data=qPackFloat(key.r>=251?float(key.g*256+key.b):age,32768.);
    qCol=vec4(data,1.);
    gl_Position=vec4((vec2(float(i)+.5,.5)+xy*.5)*4./ScreenSize-1.,.99999,1.);
}
