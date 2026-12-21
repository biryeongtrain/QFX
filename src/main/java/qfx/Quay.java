package qfx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;

/** Only the dedicated empty dimension is ever built into. The hard geometry remains playable with no pack. */
final class Quay {
    // Preserve the original dimension and its full height for existing saves.
    static final ResourceKey<Level> KEY=ResourceKey.create(Registries.DIMENSION,Identifier.parse("qfx:meridian"));
    static final ResourceKey<Level> LEGACY=ResourceKey.create(Registries.DIMENSION,Identifier.parse("qfx:quay"));
    static final Vec3 CENTER=new Vec3(0,64,0);
    static final Vec3 CONTACT=CENTER.add(1.55,.06,2.1);
    static final Vec3[] ACCENTS=arc(3),FULL_ARC=arc(8),SIDES=sides();
    private static Vec3[] arc(int subdivisions){
        Vec3[] points=new Vec3[2*subdivisions+1];
        for(int j=-subdivisions;j<=subdivisions;j++){
            double a=((double)j/subdivisions)*Math.atan(1.08);
            points[j+subdivisions]=CENTER.add(4*Math.sin(a),.12,4*Math.cos(a));
        }
        return points;
    }
    private static Vec3[] sides(){
        Vec3[] points=new Vec3[14];
        for(int i=0;i<14;i++){
            int j=i/2+1;
            points[i]=CENTER.add((i%2==0?-1:1)*.3672*j,.12,.34*j);
        }
        return points;
    }
    static boolean warnAt(int age,boolean enhanced){
        return age>=48 && age<68 && (age-48)%(enhanced?5:3)==0;
    }
    static boolean hazard(double x,double z){return z>0 && x*x+z*z<=16 && Math.abs(x)<z*1.08;}
    static void build(ServerLevel level){
        if(!level.dimension().equals(KEY))throw new IllegalArgumentException("not the quay");
        if(level.getBlockState(new BlockPos(0,59,0)).is(Blocks.LODESTONE))return;
        for(int x=-17;x<17;x++)for(int z=-19;z<16;z++){
            double a=x+.5,b=z+.5,d=Math.hypot(a,b);
            boolean stone=d<=5.2||Math.abs(a)<3||Math.abs(a)>13||b<-14||b>12;
            Block top=stone?((x+z)%5==0?Blocks.POLISHED_DEEPSLATE:Blocks.DEEPSLATE_TILES):Blocks.DARK_PRISMARINE;
            if(stone&&((Math.abs(x+.5)==2.5&&z%4==0)||(d<5.2&&d>4.7)))top=Blocks.CHISELED_POLISHED_BLACKSTONE;
            set(level,x,stone?63:62,z,top);
            if(Math.abs(a)>16||b<-18||b>14)for(int h=63;h<67;h++)set(level,x,h,z,Blocks.DEEPSLATE_BRICKS);
        }
        for(int side:new int[]{-1,1})for(int z=-12;z<=12;z+=4) {
            int x=side>0?13:-14;
            for(int h=63;h<73;h++)set(level,x,h,z,h==68?Blocks.OCHRE_FROGLIGHT:Blocks.CHISELED_DEEPSLATE);
            for(int k=0;k<4;k++)set(level,x,73,z+k,Blocks.DEEPSLATE_TILES);
            if(Math.abs(z)>4){
                int u=side>0?3:-4;
                set(level,u,63,z,Blocks.CHISELED_POLISHED_BLACKSTONE);
                set(level,u,64,z,Blocks.LANTERN);
            }
        }
        set(level,0,59,0,Blocks.LODESTONE);
    }
    static void set(ServerLevel l,int x,int y,int z,Block b){
        l.setBlock(new BlockPos(x,y,z),b.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
    }
}
