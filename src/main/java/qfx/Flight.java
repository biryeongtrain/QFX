package qfx;

import static java.lang.Math.*;
import static qfx.Requiem.Move;

/** One committed stride or attack. Blocks in X/Z, 128 headings, one quarter block per unit.
 * Server and item shader evaluate it at tick and fractional frame time respectively. */
record Flight(double x,double z,int from,int to,int units,boolean runningStart) {
    static final double LIMIT=18.5, ANGLE=PI/64;
    static final Flight HOME=new Flight(0,0,0,0,0,false);
    static double snap(double x){return rint(x*64.)/64.;}
    static Flight plan(double x,double z,int from,int to,double desired){
        return plan(x,z,from,to,desired,false);
    }
    static Flight plan(double x,double z,int from,int to,double desired,boolean runningStart){
        x=snap(x);z=snap(z);
        double along=x*sin(to*ANGLE)+z*cos(to*ANGLE);
        double edge=sqrt(max(0,along*along+LIMIT*LIMIT-x*x-z*z))-along;
        int units=clamp(min(round(desired*4),(long)floor(edge*4)),0,127);
        return new Flight(x,z,from,to,units,runningStart);
    }
    static double ease(double t,double a,double b){
        double f=clamp((t-a)/(b-a),0,1);
        return f*f*(3-2*f);
    }
    double yaw(double t){return yaw(null,t);}
    double yaw(Move move,double t){
        double pivot=move==Move.PURSUIT?ease(t,.35,5.2):ease(t,0,10);
        return (from+(((to-from+64)&127)-64)*pivot)*ANGLE;
    }
    // Interrupted pursuit uses 5 low bits for age+1 and 5 high bits for the gait.
    // Other moves retain their full frame number.
    int cutFrame(Move move,int age){
        return move==Move.PURSUIT?(min(30,units)<<5)|age:age;
    }
    static double fraction(Move m,double t){
        return switch(m){
            case PURSUIT -> {
                if(t>=16.)yield 1.;
                double u=clamp((t-1.8)/14.2,0.,1.),v=1.-u;
                yield u*u*(2.1125-1.1125*u+1.45*v*v*v);
            }
            case LANCE -> ease(t,28,42);
            case CORE -> .18*ease(t,21,31)+.82*ease(t,24,51);
            case RETURN -> .34*ease(t,17,28)+.28*ease(t,36,46)+.38*ease(t,53,64);
            case SWEEP -> ease(t,28,42);
            case STAR -> ease(t,30,58);
            default -> 0;
        };
    }
    // Start the turn over the loaded left heel. Release it before the opposite
    // heel lands. Near the rail, fade the lateral offset to stay inside the court.
    private double offset(Move m,double t,boolean lateral){
        double f=m==Move.PURSUIT&&runningStart?clamp(t/16.,0.,1.):fraction(m,t);
        double d=units*.25*f,dest=to*ANGLE;
        double straight=(lateral?sin(dest):cos(dest))*d;
        if(m!=Move.PURSUIT||from==to||t>=5.2)return straight;
        double around=yaw(m,t),start=from*ANGLE;
        double planted=lateral
            ?-.75*(cos(start)-cos(around))+.13*sin(start)-(.13-d)*sin(around)
            : .75*(sin(start)-sin(around))+.13*cos(start)-(.13-d)*cos(around);
        double weight=(1.-ease(t,1.95,5.2))*(1.-ease(hypot(x,z),16.,18.3));
        return straight+(planted-straight)*weight;
    }
    double dx(Move m,double t){return offset(m,t,true);}
    double dz(Move m,double t){return offset(m,t,false);}

    // One model tint, plus 10 bits in the otherwise unused vertical translation.
    // A 240-tick clock divides the day and is longer than the longest playable cue.
    int tint(Move m,boolean hot,long start,int old){
        int low=old>=0?old:units&15;
        return (m.ordinal()<<20)|(to<<13)|(hot?4096:0)|(low<<8)|floorMod(start,240);
    }
    // Use the sign of the display's Y tag to carry the incoming sprint state.
    // Complementing the tag keeps zero distinct and retains all ten payload bits.
    int tag(int old,int frame){
        int bits=old>=0?frame+1:(from<<3)|(units>>4);
        return runningStart?~bits:bits;
    }
}
