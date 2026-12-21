// Source, time of flight, boundary and inverse distance shared by ground and airborne fronts.
const float E_PI=3.14159265359;
float eBeat(int m,float t){
    if(m==9)return t<36.?28.:t<54.?46.:64.;
    if(m==10)return 40.+20.*clamp(floor((t-32.)/20.),0.,3.);
    return float(E_TIMING[m]);
}
float eTravel(int m){return float(E_TRAVEL[m]);}
float eProgress(float dt,int m){
    float u=clamp(dt/max(1.,eTravel(m)),0.,1.);
    return u*(1.44-.44*u);
}
float eDistance(vec2 x,int m){
    float r=length(x);
    if(m==3)return r/11.5;
    if(m==4)return (21.4-r)/12.9;
    if(m==15)return r<11.?r/8.:(21.4-r)/7.4;
    if(m==11)return r/3.65;
    if(m==2)return x.y/21.4;
    if(m==1||m==9)return r/14.;
    return r/21.4;
}
float eLimit(vec2 x,int m,float beat){
    float r=length(x),a=atan(x.x,x.y);
    if(m==1||m==9){
        if(m==9&&beat==46.)a=atan(-x.x,-x.y);
        return max(r-14.,(abs(a)-1.21)*max(1.,r));
    }
    if(m==2)return max(abs(x.x)-2.6,max(-x.y,x.y-21.4));
    if(m==3)return r-11.5;
    if(m==4)return max(8.5-r,r-21.4);
    if(m==5||m==10){
        float n=m==5?3.:2.;
        if(m==10)a-=(beat-40.)*.019634954;
        return max(r-21.4,r*abs(sin(a-round(a*n/E_PI)*E_PI/n))-1.85);
    }
    if(m==11)return r-3.65;
    if(m==15)return max(r-21.4,min(r-8.,14.-r));
    if(m==12)return r-20.85;
    return r-3.;
}

// Same palette addresses for the main mesh, near shell and projected shadows.
// The sign bit in the display tag selects the uninterrupted sprint bank.
ivec2 vPoseAt(int b,int m,int frame,int gait){
    if(m==0){
        int units=gait&31;
        if((b>=9&&b<=12)||b==21||b==22){
            int leg=b<=12?b-9:b-17;
            return qBase+ivec2(704+24*(units%12)+4*leg,121*(units/12)+frame+(gait>=32?656:0));
        }
        if(gait>=32)return qBase+ivec2(4*b,400+frame);
    }
    return qBase+ivec2(512+4*b+(m>>3)*96,1+121*(m&7)+frame);
}
