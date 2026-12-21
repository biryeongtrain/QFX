package qfx;

/** Visuals only. Never quantize a hit test or the aim used for damage. */
final class Volley {
    private Volley(){}
    static int size(int n){
        if(n<1||n>30)throw new IllegalArgumentException("strike count");
        return n<=2?2:n<=6?6:n<=14?14:30;
    }
    private static int cell(double v){return Math.clamp(Math.round(v*4),-88,88)+88;}
    static int encode(double x,double y,double z,double dx,double dz,int combo,int role){
        int heading=(int)Math.round(Math.atan2(dx,dz)*16/Math.PI)&31;
        int style=16+heading+32*role+96*(combo&1);
        int location=cell(x)+177*cell(z);
        return style<<16|(y>=64.45?32768:0)|location;
    }
}
