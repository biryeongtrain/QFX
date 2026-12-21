package qfx;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;

/** The physical floor and the visual field share a center and a 21-block playable radius. */
final class EclipseStage {
    static final ResourceKey<Level> KEY=ResourceKey.create(Registries.DIMENSION,Identifier.parse("qfx:vesper"));
    static final Vec3 O=new Vec3(0,64,0);
    static final Vec3[] SEALS={O.add(0,0,-13),O.add(13,0,0),O.add(0,0,13),O.add(-13,0,0)};
    static void create(ServerLevel l){
        if(l==null||!l.dimension().equals(KEY))return;
        ArenaFloor.prepare();
        BlockPos stamp=new BlockPos(0,60,0);
        if(l.getBlockState(stamp).is(Blocks.LODESTONE))return;
        for(int z=-24;z<24;z++)for(int x=-24;x<24;x++){
            double r=Math.hypot(x+.5,z+.5);
            if(r>=23)continue;
            l.setBlock(new BlockPos(x,63,z),(r>20.8?Blocks.POLISHED_BLACKSTONE:Blocks.POLISHED_TUFF).defaultBlockState(),Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_CLIENTS);
        }
        l.setBlock(stamp,Blocks.LODESTONE.defaultBlockState(),Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_CLIENTS);
    }
    final View view;
    final VesperLights lamps=new VesperLights();
    private final int[] seals={-1,-1,-1,-1};
    private int heat=-1,targets,flare=-1;
    private long burstUntil,hitUntil,boonUntil;
    private int poseWord;
    private Vec3 transform;
    private boolean near;
    // A hysteresis margin covers sprinting players, the moving hammer and one tick of travel.
    // Far viewers submit the original opaque rig only.
    void shell(EclipseStage shared,Requiem raid,Requiem.Fighter f){
        double x=raid.bossX-f.x,z=raid.bossZ-f.z;
        double tx=raid.tipX-f.x,tz=raid.tipZ-f.z;
        boolean show=x*x+z*z<(near?100:81)||tx*tx+tz*tz<(near?42.25:30.25);
        if(show){
            if(!near||poseWord!=shared.poseWord||transform!=shared.transform){
                poseWord=shared.poseWord;transform=shared.transform;
                pose("veil",poseWord,transform);
            }
        }else if(near)view.drop("veil");
        near=show;
    }
    private void pose(String model,int tint,Vec3 offset){
        view.pose(model,"eclipse/"+model,O,tint,offset);
    }
    EclipseStage(List<ServerPlayer> viewers){view=new View(viewers);}
    EclipseStage(ServerPlayer p){
        ScenePrimer.end(p,true);
        view=new View(p);
        view.grade("eclipse");
    }
    private void put(String key,String name,Vec3 at,int color){
        view.pose(key,"eclipse/"+name,O,color,at==O?Vec3.ZERO:at.subtract(O));
    }
    void cue(Requiem.Move move,Flight flight,boolean burning,long start,List<Vec3> marks,int old,int frame){
        if(Chroma.ENABLED){
            lamps.cue(move,flight,burning,start,marks,QfxDemo.raidAssets.path());
            lamps.update(view,start);
        }
        int action=move.ordinal();
        int h=burning?32768:0;
        int clock=flight.tint(move,burning,start,old);
        int tag=flight.tag(old,frame);
        if(old<0&&(action==6||action==7||action==12||action==13))tag=0;
        Vec3 offset=new Vec3(flight.x(),tag/512.,flight.z());
        poseWord=clock;transform=offset;
        pose("vesper",clock,offset);
        pose("field",clock,offset);
        if(heat!=h){
            heat=h;
            // Submit the opaque near geometry before the skyline and distant sky.
            for(String model:List.of("ruin","citadel","district","distant","sky","ash"))put(model,model,O,h|251);
        }
        boolean armed=switch(move){
            case SWEEP,LANCE,CORE,RIM,STAR,RETURN,WHEEL,GAP -> true;
            default -> false;
        };
        if(armed)pose("trail",clock,offset);else view.drop("trail");
        if(armed||move==Requiem.Move.KNELL)pose("warning",clock,offset);else view.drop("warning");
        if(armed||move==Requiem.Move.PURSUIT)pose("wave",clock,offset);else view.drop("wave");
        int i=0;
        for(var at:marks){
            put("meteor"+i,"warning",at,clock);
            put("spray"+i,"wave",at,clock);i++;
        }
        for(int j=i;j<targets;j++){view.drop("meteor"+j);view.drop("spray"+j);}
        targets=i;
        if(action!=6)for(i=0;i<4;i++)if(seals[i]>=0){
            seals[i]=-1;view.drop("seal"+i);view.drop("pool"+i);
        }
    }
    void seal(int index,boolean lit,long start){
        int state=lit?1:0;
        if(seals[index]==state)return;
        seals[index]=state;
        put("seal"+index,"seal",SEALS[index],state<<16);
        put("pool"+index,"warning",SEALS[index],((6+state)<<20)|Math.floorMod(start,240));
    }
    void burst(Vec3 location,long now){
        put("flare","burst",location,Math.floorMod(now,24000));
        burstUntil=now+42;flare=1;
    }
    void hit(Vec3 at,long now,int combo,int role){
        put("hit","spark",at,(1+role*3+combo-1)<<16|Math.floorMod(now,24000));
        hitUntil=now+14;
    }
    // One shared snapshot per occupied tick. Eight consecutive snapshots
    // cover the full ribbon lifetime even when all 30 players hit at once.
    private ArrayList<Integer> swings;
    void swing(Vec3 at,Vec3 forward,int combo,int role){
        if(swings==null)swings=new ArrayList<>(30);
        swings.add(Volley.encode(at.x,at.y,at.z,forward.x,forward.z,combo,role));
    }
    private void flush(long now){
        if(swings==null||swings.isEmpty())return;
        int count=Volley.size(swings.size());
        int stamp=Math.floorMod(now,24000);
        view.put("arc"+(stamp%8),"eclipse/riposte"+count,O,List.copyOf(swings),
            new Vec3((stamp>>7)/64.,(stamp&127)/64.,0));
        swings.clear();
    }
    void boon(Vec3 at,long now,boolean heal){
        put("boon","spark",at,(heal?10:11)<<16|Math.floorMod(now,24000));
        boonUntil=now+33;
    }
    void beacon(int slot,Vec3 at,boolean show){
        if(show)put("soul"+slot,"spark",at,12<<16);
        else view.drop("soul"+slot);
    }
    void step(long now){
        lamps.update(view,now);
        flush(now);
        if(flare==1&&now>=burstUntil){view.drop("flare");flare=0;}
        if(hitUntil!=0&&now>=hitUntil){view.drop("hit");hitUntil=0;}
        if(boonUntil!=0&&now>=boonUntil){view.drop("boon");boonUntil=0;}
    }
    void close(){view.close();}
    private static final Map<ServerPlayer,EclipseStage> previews=new IdentityHashMap<>();
    static int preview(ServerPlayer p,int action){
        if(!Qfx.QA||Qfx.occupied(p))return 0;
        ServerLevel l=p.level().getServer().getLevel(KEY);
        if(l==null)return 0;
        if(!p.level().dimension().equals(KEY))p.teleportTo(l,0,64,15,Set.of(),180,-13,false);
        var s=previews.computeIfAbsent(p,EclipseStage::new);
        long now=l.getServer().overworld().getGameTime();
        double d=switch(action){case 0,9->7;case 2->19;case 3->15;case 1,5->3;default->0;};
        s.cue(Requiem.Move.values()[action],Flight.plan(0,-d*.6,0,0,d),action>=8&&action!=14,now,List.of(),-1,0);
        s.pose("veil",s.poseWord,s.transform);
        if(action==6)for(int i=0;i<4;i++)s.seal(i,false,now);
        return 1;
    }
    // Isolated framebuffer comparison at a frozen tick. Never touches an active raid.
    static int previewLighting(ServerPlayer p,boolean on){
        var s=previews.get(p);
        if(!Qfx.QA||s==null)return 0;
        s.lamps.preview(s.view,p.level().getServer().overworld().getGameTime(),on);
        return 1;
    }
    static void tick(long now){for(var s:previews.values())s.step(now);}
    static void reset(){
        for(var s:previews.values())s.close();
        previews.clear();
    }
    static void stop(ServerPlayer p){var s=previews.remove(p);if(s!=null)s.close();}
}
