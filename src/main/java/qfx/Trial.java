package qfx;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import static qfx.Quay.*;
import static qfx.VisualApi.*;
import static qfx.Tracks.*;
import qfx.BudgetModel.Tier;

/** One player's view of the reusable 120 tick encounter. Server contact and hit tests are authoritative. */
final class Trial {
    final ServerPlayer p;
    final View view;
    final long epoch;
    final List<Viewer> audience;
    final ServerLevel home;
    final Vec3 returnPos;
    final float yaw,pitch;
    Tier choice=Tier.HIGH,actual;
    Tracks scene;
    long t0;
    boolean quiet,miss,duel,pressure;
    boolean wasSneaking;
    RigCatalog.Clip imported;
    boolean shadows=true,reverseSun,banks,forceFull;
    int ensemble=1;
    private boolean inside;
    private int hallKey;
    // A small margin keeps switching out of the supported volume before the cut-off.
    private boolean inGallery(){
        var eye=p.getEyePosition();
        return !forceFull&&Math.abs(eye.x)<6.8&&eye.y>63.99&&eye.y<73.7&&eye.z> -11.5&&eye.z<13.15;
    }
    private void architecture(){
        inside=inGallery();view.put("hall",inside?"gallery":"hall",CENTER,hallKey);
    }
    int still=-1,round,blocks,dodges,hits,fallback=-1;
    long defend=-100;
    Trial(ServerPlayer p,long epoch){
        this.p=p;this.epoch=epoch;
        home=p.level();returnPos=p.position();yaw=p.getYRot();pitch=p.getXRot();
        view=new View(p);
        audience=List.of(new Viewer(p.getUUID(),epoch,Role.TARGET));
    }
    private int word(long tick){
        return still>=0?0xFE0000|still:Plan02.word(7,tick%120,0);
    }
    void reset(){
        if(scene!=null)scene.close();
        view.clearNodes();clearStandin();scene=null;actual=null;
    }
    void setup(long tick,Tier quality,boolean guard) {
        reset();pressure=guard;actual=quality;
        if(quality==Tier.HIGH||quality==Tier.SHOW){
            String tier=quality==Tier.SHOW?"show":"high";
            view.grade(!guard?"shaded_"+tier:tier);
        } else {
            view.grade(null);
            var e=new net.minecraft.world.entity.animal.golem.IronGolem(EntityTypes.IRON_GOLEM,p.level());
            fallback=e.getId();
            p.connection.send(new ClientboundAddEntityPacket(fallback,e.getUUID(),0,64,0,0,0,EntityTypes.IRON_GOLEM,0,Vec3.ZERO,0));
        }
        begin(tick);
    }
    void swap(RigCatalog.Clip clip){
        imported=clip;still=-1;duel=false;
        if(!advanced())return;
        view.drop("impact");
        if(clip!=null)view.drop("sweep");
        begin(p.level().getServer().overworld().getGameTime());
    }
    boolean advanced(){return actual==Tier.HIGH||actual==Tier.SHOW;}
    void begin(long tick){
        if(scene!=null)scene.close();
        round++;t0=tick;
        view.drop("chroma");
        scene=QfxDemo.director.open(new Key(p.getUUID(),(epoch<<32)|(round&0xffffffffL),"qfx:meridian"));
        var zero=new Point(0,64,0);
        int span=imported==null?120:Math.max(120,Math.round(imported.millis()/50f));
        scene.play(new Scope(1,tick,span,audience),new World(new Zone("port:wet_quay","quay-v2",zero,"rain",0)));
        scene.play(new Scope(2,tick,span,audience),new Motion(new Action(new Actor(1,scene.key().generation(),"warden","bronze"),"port:slash","blade_tip",tick+68)));
        if(!quiet&&!pressure)scene.play(new Scope(3,tick,span,audience),new Particles(new Emitter("rain","rain",zero,new Point(0,-1,0),263,Plan02.limits(actual).weatherQuads())));
        if(!miss&&imported==null) {
            if(still>=68&&still<92)impact(tick);
        }
    }
    void impact(long tick){
        var hit=new Point(CONTACT.x,CONTACT.y,CONTACT.z);
        scene.emit(new Cue(4,"qfx:stone_impact",tick,24,hit,hit,new Point(0,1,0),263,audience));
    }
    void start(long id,Object track){
        if(!advanced())return;
        int key=word(t0);
        int litKey=reverseSun?key-65536:key;
        int flags=(miss?1:0)|(quiet?2:0);
        if(track instanceof World){
            view.put("sky","sky",CENTER,0xffffff);
            hallKey=litKey;architecture();
            view.put("water","water",CENTER,pressure?0x010000:actual==Tier.SHOW?0x0c0000:0x050000);
            if(banks)view.put("banks","banks",CENTER,litKey);
            int sun=2;

            int surface=((32+(sun<<2)+(still>=0?16:0)+flags)<<16)|(key&65535);
            if(imported!=null)surface=(32+8+16+3)<<16;
            view.put("arena","arena",CENTER,surface);
        } else if(track instanceof Motion) {
            if(imported!=null){
                int period=Math.max(1,Math.round(imported.millis()/50f));
                int pose=still>=0?still:Plan02.word(12,24000%period==0?t0%period:t0,0)&65535;
                view.put("actor",imported.model(),CENTER,((still>=0?(reverseSun?251:254):(reverseSun?15:12))<<16)|pose);
                if(!pressure)lights(((still>=0?(reverseSun?251:254):(reverseSun?15:12))<<16)|pose,imported.model().substring(4));
                return;
            }
            view.put("actor","actor/v2",CENTER,litKey);
            if(!pressure)lights(litKey,"warden");
            if(!quiet)view.put("sweep","sweep",CENTER,key);
        } else if(track instanceof Particles m){
            view.put("rain","rain_"+m.emitter().tierCap(),CENTER,0x010107);
        } else if(track instanceof Cue c) {
            if(!quiet){
                Vec3 at=new Vec3(c.origin().x(),c.origin().y(),c.origin().z());
                if(!pressure && still<0)Chroma.submit(view,CENTER,List.of(
                    Chroma.Source.flash(at.add(0,1.12,0),0x62dcff,9,1.64,c.startTick(),18),
                    Chroma.Source.ring(at.add(0,.46,0),0x49cfff,7,c.startTick())),actual);
                view.put("impact","impact_"+(pressure?128:Plan02.limits(actual).burstQuads()),at,key);
            }
        }
    }
    private static final Vec3[] WINGS={
        CENTER.add(-3.56,0,-.75),CENTER.add(3.56,0,-.75),CENTER.add(0,0,-4.15),
        CENTER.add(-3.9,0,-4.2),CENTER.add(3.9,0,-4.2),CENTER.add(-7.3,0,-3.2),CENTER.add(7.3,0,-3.2),
        CENTER.add(-1.95,0,-7.55),CENTER.add(1.95,0,-7.55),CENTER.add(-5.85,0,-7.55),CENTER.add(5.85,0,-7.55),
        CENTER.add(-9.5,0,-7.55),CENTER.add(9.5,0,-7.55),CENTER.add(-3.9,0,-10.9),CENTER.add(3.9,0,-10.9)
    };
    private void lights(int word,String key){
        if(ensemble==1){view.lens(CENTER,shadows?word:0,key);return;}
        var set=new ArrayList<ShadowSet.Pose>(ShadowSet.MAX);
        if(shadows)set.add(new ShadowSet.Pose(CENTER,word,key));
        for(int i=0;i<ensemble-1;i++){
            int phase=(i+1)*27;
            int encoded=still>=0 ? ((reverseSun?253:254)<<16)|((still+phase)%120)
                : Plan02.word(reverseSun?6:7,Math.floorMod(t0-phase,120L),0);
            view.put("wing"+i,"actor/v2",WINGS[i],encoded);
            if(shadows)set.add(new ShadowSet.Pose(WINGS[i],encoded,"warden"));
        }
        view.shadows(CENTER,set);
    }
    void end(long id){if(id==4){view.drop("impact");view.drop("chroma");}}
    void tick(long tick,boolean guard){
        Tier tier=choice;
        if(actual!=tier||guard!=pressure)setup(tick,tier,guard);
        if(advanced()&&inGallery()!=inside)architecture();
        if(still>=0){if(tick-t0>=118)begin(tick);return;}
        if(tick-t0>=(imported==null?120:Math.max(1,Math.round(imported.millis()/50f))))begin(tick);
        int a=(int)(tick-t0);
        if(!advanced()&&!quiet&&a%2==0)particle(ParticleTypes.RAIN,new Vec3(0,69,2),70,5,3,6,.12);
        if(a%50==0&&!quiet)sound(SoundEvents.WEATHER_RAIN,.19f,.89f);
        if(imported!=null){
            if(p.getY()<59)move(0,64,8,180,0);
            return;
        }
        if(a==12)sound(SoundEvents.AMETHYST_BLOCK_CHIME,.62f,.76f);
        if(a==48){sound(SoundEvents.BEACON_ACTIVATE,.42f,1.35f);
            if(duel||!advanced())p.sendSystemMessage(Component.literal("◆  베기 예고    /    측면으로 회피"),true);}
        // Independent world-space warning survives loss of the HUD or post chain.
        // Only the redundant accent is sparse; vanilla still has both wedge edges.
        if(Quay.warnAt(a,advanced())){
            Vec3[] arc=advanced()?Quay.ACCENTS:Quay.FULL_ARC;
            for(Vec3 pt:arc)particle(ParticleTypes.SMALL_FLAME,pt,1,0,0,0,0);
            if(!advanced())for(Vec3 pt:Quay.SIDES)particle(ParticleTypes.SMALL_FLAME,pt,1,0,0,0,0);
        }
        boolean sneaking=p.isShiftKeyDown();
        if(duel&&sneaking&&!wasSneaking)defend=tick;
        wasSneaking=sneaking;
        if(a==64)sound(SoundEvents.PLAYER_ATTACK_SWEEP,.74f,.75f);
        if(a==68&&!miss){
            impact(tick);
            sound(SoundEvents.ANVIL_LAND,.43f,1.34f);
            if(!advanced())particle(ParticleTypes.CRIT,CONTACT,38,.24,.15,.23,.34);
            if(duel){
                boolean inside=hazard(p.getX(),p.getZ())&&Math.abs(p.getY()-64)<2.5;
                if(!inside)dodges++;else if(tick-defend<=5)blocks++;else hits++;
                p.sendSystemMessage(Component.literal("회피 "+dodges+"    방어 "+blocks+"    피격 "+hits),true);
            }
        }
        if(a==92&&!miss)sound(SoundEvents.AMETHYST_BLOCK_CHIME,.45f,1.42f);
        if(p.getY()<59)move(0,64,8,180,0);
    }
    void move(double x,double y,double z,float yaw,float pitch){
        p.teleportTo(p.level(),x,y,z,Set.of(),yaw,pitch,false);
    }
    void particle(ParticleOptions type,Vec3 pt,int n,double x,double y,double z,double speed){
        p.level().sendParticles(p,type,false,false,pt.x,pt.y,pt.z,n,x,y,z,speed);
    }
    void sound(SoundEvent event,float vol,float tone){
        p.connection.send(new ClientboundSoundPacket(Holder.direct(event),SoundSource.AMBIENT,0,65,1,vol,tone,263+round));
    }
    void clearStandin(){if(fallback!=-1){p.connection.send(new ClientboundRemoveEntitiesPacket(fallback));fallback=-1;}}
    void close(boolean exit){
        reset();view.grade(null);
        if(!exit||!p.level().dimension().equals(KEY))return;
        if(home.dimension().equals(KEY)||home.dimension().equals(LEGACY)){
            var main=home.getServer().overworld();
            var spawn=p.adjustSpawnLocation(main,main.getRespawnData().pos());
            p.teleportTo(main,spawn.getX()+.5,spawn.getY(),spawn.getZ()+.5,Set.of(),0,0,false);
        }else p.teleportTo(home,returnPos.x,returnPos.y,returnPos.z,Set.of(),yaw,pitch,false);
    }
}
