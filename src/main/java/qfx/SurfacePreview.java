package qfx;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** A per-viewer camera and light list, plus shared dirty voxel pages. */
final class SurfacePreview {
    private final Map<UUID,Area> areas=new LinkedHashMap<>();
    boolean active(ServerPlayer p){return areas.containsKey(p.getUUID());}
    int open(ServerPlayer p,String mode,int radius,RigCatalog.Clip clip){
        if(VesperRaid.inArena(p))return 0;
        ScenePrimer.end(p,true);
        var a=areas.get(p.getUUID());
        if(a!=null&&(a.p!=p||a.level!=p.level())){detach(a.p,a.p==p);a=null;}
        if(mode.equals("off")||mode.equals("wateroff")){
            if(a==null)return 1;
            if(mode.equals("off"))a.dropActors();else a.dropField(true);
            if(a.empty())detach(p,true);else a.refresh();
            return 1;
        }
        if(p.level().dimension().equals(Quay.KEY)||p.level().dimension().equals(Quay.LEGACY)){
            p.sendSystemMessage(Component.literal("QFX · 일반 월드에서 사용하세요."));return 0;
        }
        if(Qfx.QA&&mode.equals("verify")){
            if(a==null||a.field==null)return 0;
            a.view.grade("verify");return 1;
        }
        if(mode.equals("reverse")||mode.equals("toggle")){
            if(a==null||a.actors.isEmpty())return 0;
            if(mode.equals("reverse"))a.reverse=!a.reverse;else a.shade=!a.shade;
            a.refresh();return 1;
        }
        if(a==null){
            QfxDemo.probes.detach(p,true);
            a=new Area(p);areas.put(p.getUUID(),a);
        }
        boolean add=mode.equals("add");
        if(add||mode.equals("cast")){
            if(!add)a.dropActors();
            if(a.actors.size()>=ShadowSet.MAX){
                p.sendSystemMessage(Component.literal("QFX · 동시 투영 한도는 "+ShadowSet.MAX+"명입니다."));return 0;
            }
            if(!a.empty()&&a.anchor().distanceToSqr(p.position())>48*48){
                p.sendSystemMessage(Component.literal("QFX · 기준점에서 48블록 안에 배치하세요."));return 0;
            }
            a.actors.add(new Actor(p.position(),clip,p.level().getServer().overworld().getGameTime()));
        }else{
            var key=new TerrainField.Key(p.level(),p.getBlockX(),(int)Math.floor(p.getY()),p.getBlockZ(),radius,!mode.equals("mirror"));
            if(a.actors.stream().anyMatch(actor->actor.at.distanceToSqr(key.at())>48*48)){
                p.sendSystemMessage(Component.literal("QFX · 캐릭터에서 48블록 안에 수면을 배치하세요."));return 0;
            }
            if(a.field==null||!a.field.field.key.equals(key)){
                a.dropField(true);
                a.field=Qfx.surfaces.new Projection(a.view,key);
                a.field.sync();
            }
        }
        a.refresh();return 1;
    }
    void detach(ServerPlayer p,boolean send){
        Area a=areas.get(p.getUUID());
        if(a!=null&&a.p==p){areas.remove(p.getUUID());a.close(send);}
    }
    void tick(long now,boolean pressure){
        if(areas.isEmpty())return;
        for(var it=areas.values().iterator();it.hasNext();){
            Area a=it.next();
            if(a.p.level()!=a.level||!a.p.isAlive()||a.p.position().distanceToSqr(a.anchor())>64*64){
                a.close(true);it.remove();continue;
            }
            if(a.field!=null)a.field.sync();
            boolean due=false;
            for(var actor:a.actors)if(24000%actor.period!=0&&now-actor.start>=actor.period){actor.start=now;due=true;}
            if(due)a.refresh();
        }
    }
    void clear(){for(var a:areas.values())a.close(true);areas.clear();}
    private static final class Actor {
        final Vec3 at;
        final RigCatalog.Clip clip;
        final int period;
        long start;
        Actor(Vec3 at,RigCatalog.Clip clip,long now){
            this.at=at;this.clip=clip;start=now;
            period=clip==null?120:Math.max(1,Math.round(clip.millis()/50f));
        }
    }
    private final class Area {
        final ServerPlayer p;
        final ServerLevel level;
        final View view;
        final List<Actor> actors=new ArrayList<>();
        LiveSurface.Projection field;
        boolean reverse,shade=true;
        Area(ServerPlayer p){this.p=p;level=p.level();view=new View(p);}
        boolean empty(){return actors.isEmpty()&&field==null;}
        Vec3 anchor(){return field==null?actors.getFirst().at:field.field.key.at();}
        void dropField(boolean send){
            if(field!=null){field.dropField(send);field=null;}
        }
        void dropActors(){
            for(int i=0;i<actors.size();i++)view.drop("caster"+i);
            actors.clear();reverse=false;shade=true;
        }
        void close(boolean send){dropField(false);if(send)view.close();}
        void refresh(){
            var poses=new ArrayList<ShadowSet.Pose>(actors.size());
            for(int i=0;i<actors.size();i++){
                var actor=actors.get(i);
                var clip=actor.clip;
                int word=Plan02.word(clip==null?(reverse?6:7):(reverse?15:12),actor.start,i);
                view.put("caster"+i,clip==null?"actor/v2":clip.model(),actor.at,word);
                if(shade)poses.add(new ShadowSet.Pose(actor.at,word,clip==null?"warden":clip.model().substring(4)));
            }
            view.shadows(anchor(),poses);view.grade(field==null?"cast":"live");
            if(Qfx.QA)Qfx.LOG.info("scene field={} actors={} shadows={} reversed={} tick={}",field!=null,actors.size(),poses.size(),reverse,level.getServer().overworld().getGameTime());
        }
    }
}
