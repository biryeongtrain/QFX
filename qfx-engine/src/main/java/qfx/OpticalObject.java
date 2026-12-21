package qfx;

import java.util.Objects;
import net.minecraft.world.phys.Vec3;

/** Finite optical solid. Prisms have a triangular local XZ cross-section, extruded along Y.
 * Both broad faces of a mirror reflect. Its narrow frame absorbs. */
public record OpticalObject(Kind kind,Pose pose,int rgb,double index,double dispersion) {
    public enum Kind { BLOCK, MIRROR, PRISM, PANEL, EMITTER }
    public OpticalObject {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(pose);
        if((rgb&~0xffffff)!=0 || !(index>=1&&index<=3) || !(dispersion>=0&&dispersion<=.5)
                ||index-dispersion<1||index+dispersion>3)throw new IllegalArgumentException("colour or index of refraction");
    }
    public OpticalObject(Kind kind,Pose pose,int rgb){this(kind,pose,rgb,1.5,.035);}
    public OpticalObject at(Pose pose){return new OpticalObject(kind,pose,rgb,index,dispersion);}
    public boolean opaque(){return kind!=Kind.PRISM&&kind!=Kind.EMITTER;}

    /** Full extents in blocks. Minecraft yaw and pitch, then local roll, in degrees. */
    public record Pose(Vec3 center,Vec3 size,double yaw,double pitch,double roll){
        public Pose {
            requirePoint(center);
            if(!(size.x>=.015625&&size.y>=.015625&&size.z>=.015625&&size.x<=32&&size.y<=32&&size.z<=32)
                    ||!Double.isFinite(yaw)||!Double.isFinite(pitch)||!Double.isFinite(roll))
                throw new IllegalArgumentException("optical pose");
        }
        public Pose(Vec3 center,Vec3 size){this(center,size,0,0,0);}
        public Pose move(Vec3 center){return new Pose(center,size,yaw,pitch,roll);}
        public Pose rotate(double yaw,double pitch,double roll){return new Pose(center,size,yaw,pitch,roll);}
        public Pose resize(Vec3 size){return new Pose(center,size,yaw,pitch,roll);}
        private static double angle(double a,double b,double t){return a+Math.IEEEremainder(b-a,360)*t;}
        public Pose interpolate(Pose end,double u){
            if(!(u>=0&&u<=1))throw new IllegalArgumentException("interpolation outside [0,1]");
            if(u==0)return this;
            if(u==1)return end;
            return new Pose(center.lerp(end.center,u),size.lerp(end.size,u),angle(yaw,end.yaw,u),
                    angle(pitch,end.pitch,u),angle(roll,end.roll,u));
        }
    }
    static void requirePoint(Vec3 point){
        if(!(Math.abs(point.x)<=30_000_000&&Math.abs(point.z)<=30_000_000&&Math.abs(point.y)<=30_000_000))
            throw new IllegalArgumentException("invalid position or direction");
    }

    /** Compiled once per pose, reused by all rays, sensors and viewers. */
    static final class Solid {
        final int id;
        final OpticalObject object;
        final Vec3 center,half,x,y,z;
        final Vec3[] normals;
        final double[] offsets;
        Solid(int id,OpticalObject obj){
            this.id=id;this.object=obj;
            var p=obj.pose;
            center=p.center;half=p.size.scale(.5);
            double a=Math.toRadians(-p.yaw),b=Math.toRadians(p.pitch),c=Math.toRadians(p.roll);
            double ca=Math.cos(a),sa=Math.sin(a),cb=Math.cos(b),sb=Math.sin(b),cc=Math.cos(c),sc=Math.sin(c);
            x=new Vec3(ca*cc+sa*sb*sc,cb*sc,-sa*cc+ca*sb*sc);
            y=new Vec3(-ca*sc+sa*sb*cc,cb*cc,sa*sc+ca*sb*cc);
            z=new Vec3(sa*cb,-sb,ca*cb);
            if(obj.kind==Kind.PRISM){
                double k=half.x/(2*half.z),factor=1/Math.sqrt(1+k*k);
                normals=new Vec3[]{y,y.scale(-1),z.scale(-1),x.add(z.scale(k)).scale(factor),z.scale(k).subtract(x).scale(factor)};
                double side=half.x*.5*factor;
                offsets=new double[]{half.y,half.y,half.z,side,side};
            }else{
                normals=new Vec3[]{x,x.scale(-1),y,y.scale(-1),z,z.scale(-1)};
                offsets=new double[]{half.x,half.x,half.y,half.y,half.z,half.z};
            }
        }
        Vec3 facePoint(double u,double v){
            return center.add(x.scale(half.x*u)).add(y.scale(half.y*v)).add(z.scale(half.z));
        }
        // Intersect a convex polytope by clipping against its outward half spaces.
        Hit hit(Vec3 p,Vec3 d,double end){
            double lo=-Double.MAX_VALUE,hi=Double.MAX_VALUE;
            int enter=-1,exit=-1;
            double rx=p.x-center.x,ry=p.y-center.y,rz=p.z-center.z;
            for(int i=0;i<normals.length;i++){
                Vec3 n=normals[i];
                double v=n.dot(d),q=offsets[i]-(rx*n.x+ry*n.y+rz*n.z);
                if(Math.abs(v)<1.e-11){if(q<0)return null;continue;}
                double t=q/v;
                if(v<0){if(t>lo){lo=t;enter=i;}}
                else if(t<hi){hi=t;exit=i;}
                if(lo>hi||hi<Optics.EPS||lo>end)return null;
            }
            if(lo>=Optics.EPS)return new Hit(this,lo,normals[enter],false);
            return hi<=end?new Hit(this,hi,normals[exit],true):null;
        }
    }
    record Hit(Solid body,double distance,Vec3 normal,boolean inside){}
}
