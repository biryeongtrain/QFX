package qfx;
import java.util.*;
import java.nio.ByteBuffer;
import qfx.VisualApi.Point;

/** CPU specification for one 40-tint page. Big-endian RGB. Not a network channel. */
public final class SignalV1 {
    public static final int SIZE=120, SLOT=27;
    public record Anchor(int chunkX,int y,int chunkZ){
        public Anchor {
            check(chunkX,-8388608,8388607); check(chunkZ,-8388608,8388607);
            check(y,-32768,32767);
        }
    }
    /** Normal coordinates are already octahedrally encoded (unsigned 8-bit each). */
    public record Fx(int kind,int paletteFlags,int serial,int start,int ttl,
                     Point a,Point b,int nx,int ny,int radius256,int gain,int seed,int aux0,int aux1){
        public Fx {
            check(kind,1,4); check(start,0,23999); check(ttl,1,80); check(radius256,0,65535);
            for (int v : new int[]{paletteFlags,serial,nx,ny,gain,seed,aux0,aux1}) check(v,0,255);
            Objects.requireNonNull(a); Objects.requireNonNull(b);
        }
    }
    static void check(long v,long lo,long hi){
        if(v<lo||v>hi)throw new IllegalArgumentException(v+" outside "+lo+".."+hi);
    }
    static void put24(ByteBuffer b,int v){b.put((byte)(v>>16)).putShort((short)v);}
    static int get24(ByteBuffer b){return (b.get()<<16)|Short.toUnsignedInt(b.getShort());}
    static short coord(double d){long n=Math.round(d*32);check(n,-32768,32767);return(short)n;}
    static void point(ByteBuffer b, Point p,Anchor o){
        b.putShort(coord(p.x()-16d*o.chunkX)).putShort(coord(p.y()-o.y)).putShort(coord(p.z()-16d*o.chunkZ));
    }
    static Point readPoint(ByteBuffer b,Anchor o){
        return new Point(16d*o.chunkX+b.getShort()/32d,o.y+b.getShort()/32d,16d*o.chunkZ+b.getShort()/32d);
    }
    static int u(ByteBuffer b){return Byte.toUnsignedInt(b.get());}
    static int us(ByteBuffer b){return Short.toUnsignedInt(b.getShort());}
    static byte sum(byte[] bytes,int offset,int slot){
        int n=slot;
        for(int j=0;j<12;j++)n+=bytes[j]&255;
        for(int j=offset;j<offset+26;j++)n+=bytes[j]&255;
        return (byte)n;
    }
    public static byte[] encode(Anchor o,Map<Integer,Fx> slots){
        var b=ByteBuffer.allocate(SIZE);
        int mask=0;
        for(int i:slots.keySet()){check(i,0,3);mask|=1<<i;Objects.requireNonNull(slots.get(i));}
        b.put((byte)81).put((byte)70).put((byte)1).put((byte)mask);
        put24(b,o.chunkX);put24(b,o.chunkZ);b.putShort((short)o.y);
        for(int i=0;i<4;i++){
            Fx f=slots.get(i);if(f==null)continue;
            int at=12+SLOT*i;b.position(at);
            b.put((byte)f.kind).put((byte)f.paletteFlags).put((byte)f.serial)
                .putShort((short)f.start).put((byte)f.ttl);
            point(b,f.a,o);point(b,f.b,o);
            b.put((byte)f.nx).put((byte)f.ny).putShort((short)f.radius256)
                .put((byte)f.gain).put((byte)f.seed).put((byte)f.aux0).put((byte)f.aux1);
            b.put(sum(b.array(),at,i));
        }
        return b.array();
    }
    public static List<Integer> colors(byte[] raw){
        if(raw.length!=SIZE)throw new IllegalArgumentException("page length");
        var b=ByteBuffer.wrap(raw);var result=new ArrayList<Integer>(40);
        while(b.hasRemaining())result.add(get24(b)&0xffffff);
        return List.copyOf(result);
    }
    /** Reject an invalid header. A corrupt or expired slot is absent, never a hit. */
    public static Map<Integer,Fx> decode(byte[] bytes,long now){
        if(bytes.length!=SIZE)return Map.of();
        var b=ByteBuffer.wrap(bytes);
        if(u(b)!=81||u(b)!=70||u(b)!=1)return Map.of();
        int mask=u(b);if(mask>15)return Map.of();
        int x=get24(b),z=get24(b);var o=new Anchor(x,b.getShort(),z);
        var result=new TreeMap<Integer,Fx>();
        for(int i=0;i<4;i++){
            int at=12+i*SLOT;
            if((mask&(1<<i))==0 || bytes[at+26]!=sum(bytes,at,i))continue;
            b.position(at);
            int kind=u(b),pf=u(b),serial=u(b),start=us(b),ttl=u(b);
            if(kind<1||kind>4||start>=24000||ttl<1||ttl>80||
                Math.floorMod(Math.floorMod(now,24000)-start,24000)>=ttl)continue;
            result.put(i,new Fx(kind,pf,serial,start,ttl,readPoint(b,o),readPoint(b,o),
                u(b),u(b),us(b),u(b),u(b),u(b),u(b)));
        }
        return Collections.unmodifiableMap(result);
    }
}

