package qfx;

import java.awt.image.BufferedImage;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

/** Pure, bounded voxel ray caster. No access to a level or a live player from the worker. */
final class VoxelCapture {
    static final int SIDE=320;
    record Grid(int radius,double height,int[] blocks,byte[] mask) {
        Grid {
            int n=2*radius+1;
            if(radius<1 || radius>32 || blocks.length!=n*n*n || mask.length!=n*n || height<0||height>=1)
                throw new IllegalArgumentException("Grid bounds");
        }
        int side(){return radius*2+1;}
        int index(int x,int y,int z){return (y*side()+z)*side()+x;}
    }
    record Result(byte[] zip,String sha1,String fingerprint,int hits,long nanos) {}
    static int ray(Grid g,double dx,double dy,double dz) {
        int n=g.side(),x=g.radius,y=x,z=x;
        int sx=dx<0?-1:1,sy=dy<0?-1:1,sz=dz<0?-1:1;
        double vx=dx==0?1e12:Math.abs(1/dx),vy=dy==0?1e12:Math.abs(1/dy),vz=dz==0?1e12:Math.abs(1/dz);
        double tx=vx*.5,ty=vy*(dy<0?g.height:1.-g.height),tz=vz*.5;
        double len=Math.sqrt(dx*dx+dy*dy+dz*dz);
        while(true){
            double along;int light;
            if(tx<=ty && tx<=tz){along=tx;tx+=vx;x+=sx;light=sx<0?204:174;}
            else if(ty<=tz){along=ty;ty+=vy;y+=sy;light=sy<0?255:126;}
            else {along=tz;tz+=vz;z+=sz;light=sz<0?238:198;}
            if(x<0||y<0||z<0||x>=n||y>=n||z>=n||along*len>=42.4)return 0;
            int color=g.blocks[g.index(x,y,z)];
            if(color==0)continue;
            int intensity=Math.max(light,Math.min(255,(color>>>24)*17));
            int r=((color>>16)&255)*intensity/255,green=((color>>8)&255)*intensity/255,b=(color&255)*intensity/255;
            int depth=(int)Math.max(1,Math.min(254,Math.round(along*len*6)));
            return (depth<<24)|(r<<16)|(green<<8)|b;
        }
    }
    static int face(Grid g,int f,double u,double v){
        return switch(f){
            case 0->ray(g,1,-v,-u); case 1->ray(g,-1,-v,u);
            case 2->ray(g,u,1,v); case 3->ray(g,u,-1,-v);
            case 4->ray(g,u,-v,1);case 5->ray(g,-u,-v,-1);
            default->throw new IllegalArgumentException("face");
        };
    }
    static String hash(byte[] bytes,String algorithm)throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(bytes));
    }
    static String fingerprint(Grid grid)throws Exception {
        var buffer=java.nio.ByteBuffer.allocate(12+4*grid.blocks.length+grid.mask.length);
        buffer.putInt(grid.radius).putDouble(grid.height);
        for(int b:grid.blocks)buffer.putInt(b);
        buffer.put(grid.mask);
        return hash(buffer.array(),"SHA-256");
    }
    private static void put(ZipOutputStream z,String path,byte[] bytes)throws IOException{
        ZipEntry entry=new ZipEntry(path);entry.setTimeLocal(java.time.LocalDateTime.of(2026,1,1,0,0));
        z.putNextEntry(entry);z.write(bytes);z.closeEntry();
    }
    static Result render(Grid g,String previous,byte[] carrier)throws Exception {
        long start=System.nanoTime();
        String key=fingerprint(g);
        if(key.equals(previous))return new Result(null,"",key,0,System.nanoTime()-start);
        BufferedImage image=ImageIO.read(new ByteArrayInputStream(carrier));
        if(image==null||image.getWidth()!=1024||image.getHeight()!=1024)throw new IOException("missing QFX terrain template");
        int count=0;
        for(int f=0;f<6;f++)for(int y=0;y<SIDE;y++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            double v=2.*(y+.5)/SIDE-1.;
            for(int x=0;x<SIDE;x++){
                double u=2.*(x+.5)/SIDE-1.;
                int pixel=face(g,f,u,v);
                if(pixel==0){
                    int sky=(int)(Math.min(1,Math.abs(v)) * 29);
                    pixel=0xff000000|(69+sky)<<16|(132+sky)<<8|175+sky;
                }else count++;
                image.setRGB((f%3)*SIDE+x,176+(f/3)*SIDE+y,pixel);
            }
        }
        for(int z=0;z<g.side();z++)for(int x=0;x<g.side();x++)
            image.setRGB(x,850+z,g.mask[z*g.side()+x]==0?0xff000000:0xffffffff);
        var raw=new ByteArrayOutputStream();
        ImageIO.write(image,"png",raw);
        var output=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(output)){
            put(zip,"pack.mcmeta","{\"pack\":{\"description\":\"QFX local reflection\",\"min_format\":[97,1],\"max_format\":[97,1]}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            put(zip,"assets/qfx/textures/item/terrain.png",raw.toByteArray());
        }
        byte[] bytes=output.toByteArray();
        return new Result(bytes,hash(bytes,"SHA-1"),key,count,System.nanoTime()-start);
    }
}
