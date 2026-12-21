// Affine skin palette, four independent per-vertex influences and two samples.
mat4x3 qJoint(int j,int frame,int bones){
    int stride=128/bones;
    ivec2 at=qBase+ivec2(((frame%stride)*bones+j)*8,384+frame/stride);
    mat4x3 m;
    for(int c=0;c<4;c++){
        ivec2 p=at+ivec2(c*2,0);
        m[c]=(vec3(qRead(p)*256+qRead(p+ivec2(1,0)))-32768.)/(c==3?1024.:8192.);
    }
    return m;
}
float qWeight(int offset,int width,int frame,int channel){
    int i=frame*width+channel;
    ivec3 k=qRead(qBase+ivec2(i%1024,offset+i/1024));
    return (float(k.r*256+k.g)-32768.)/4096.;
}
void qMorph(int id,float f,inout vec3 p,inout vec3 n){
    ivec3 curve=qRead(qBase+ivec2(514,0)),rows=qRead(qBase+ivec2(515,0));
    ivec2 at=qBase+ivec2((id%32)*32,rows.r*256+rows.g+id/32);
    ivec3 meta=qRead(at);
    for(int j=0;j<min(meta.g,8);j++){
        int channel=meta.r+j,row=curve.r*256+curve.g;
        float w=mix(qWeight(row,curve.b,int(f),channel),qWeight(row,curve.b,int(f)+1,channel),fract(f));
        ivec2 k=at+ivec2(1+j*3,0);
        p+=(vec3(qRead(k)*256+qRead(k+ivec2(1,0)))-32768.)*(w/2048.);
        n+=(vec3(qRead(k+ivec2(2,0)))-128.)*(w/63.);
    }
    if(dot(n,n)>.00001)n=normalize(n);
}
void qSkin(int i,int k,float ticks,out vec3 p,out vec3 n){
    ivec3 meta=qRead(qBase+ivec2(512,0)),lengths=qRead(qBase+ivec2(513,0));
    float ms=float((lengths.x<<16)|(lengths.y<<8)|lengths.z);
    float f=fract(ticks*50./max(1.,ms))*float(meta.y*256+meta.z);
    ivec2 rec=qBase+ivec2((i%32)*32,128+i/32);
    ivec2 at=rec+ivec2(k*7,0);
    vec3 bind=(vec3(qRead(at)*256+qRead(at+ivec2(1,0)))-32768.)/512.;
    vec3 normal=(vec3(qRead(at+ivec2(2,0)))-128.)/127.;
    ivec3 a=qRead(at+ivec2(3,0)),b=qRead(at+ivec2(4,0)),c=qRead(at+ivec2(5,0));
    ivec3 st=qRead(at+ivec2(6,0));
    int morph=c.z*256+st.z;
    if(morph>0)qMorph(morph-1,f,bind,normal);
    ivec4 ids=ivec4(a,b.x);vec4 weights=vec4(b.yz,c.xy)/255.;
    mat4x3 blend=mat4x3(0.);
    for(int j=0;j<4;j++){
        if(weights[j]<=0.)break;
        mat4x3 m=qJoint(ids[j],int(f),meta.x);
        if(fract(f)>.00001)m+=(qJoint(ids[j],int(f)+1,meta.x)-m)*fract(f);
        blend+=m*weights[j];
    }
    p=blend*vec4(bind,1.);
    mat3 basis=mat3(blend);
    n=abs(determinant(basis))>.0001?normalize(transpose(inverse(basis))*normal):normal;
    qUV=vec2(st.xy)/255.;
    ivec3 tile=qRead(rec+ivec2(30,0));
    qCol=vec4(vec3(qRead(rec+ivec2(28,0)))/255.,float(tile.x+8*tile.y));
    qMaterial=vec4(vec3(qRead(rec+ivec2(29,0)))/255.,1.);
}
vec2 qLightSlope(float t,float dir){
    return dir*vec2(1.02+.18*sin(t*.052359878),-.55+.12*cos(t*.052359878));
}
