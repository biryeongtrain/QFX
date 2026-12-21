package qfx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Bit 0 covers the bottom half, bit 1 the top. Unknown chunks always stop a ray. */
@FunctionalInterface
public interface OpticalTerrain {
    OpticalTerrain EMPTY=(x,y,z)->0;
    int mask(int x,int y,int z);
    default long revision(){return 0;}

    static OpticalTerrain loaded(ServerLevel level){
        return new LoadedOptics(level);
    }

    /** Distance to the first occupied half-block. Direction is a unit vector. */
    default double distance(Vec3 p,Vec3 d,double length){
        if(this==EMPTY)return Double.POSITIVE_INFINITY;
        int x=floor(p.x),y=floor(p.y*2),z=floor(p.z);
        int sx=d.x<0?-1:1,sy=d.y<0?-1:1,sz=d.z<0?-1:1;
        double dx=1/Math.abs(d.x),dy=.5/Math.abs(d.y),dz=1/Math.abs(d.z);
        double tx=next(p.x,x,sx,dx),ty=next(p.y*2,y,sy,dy),tz=next(p.z,z,sz,dz);
        double t=0;
        while(t<length){
            double stop=Math.min(tx,Math.min(ty,tz));
            if(stop>t && (mask(x,y>>1,z)&(1<<(y&1)))!=0)return t;
            if(stop>=length)break;
            if(tx<=stop){x+=sx;tx+=dx;}
            if(ty<=stop){y+=sy;ty+=dy;}
            if(tz<=stop){z+=sz;tz+=dz;}
            t=stop;
        }
        return Double.POSITIVE_INFINITY;
    }
    private static int floor(double a){return (int)Math.floor(a);}
    private static double next(double a,int cell,int step,double delta){
        return Double.isInfinite(delta)?delta:(step<0?a-cell:cell+1.-a)*delta;
    }
}
