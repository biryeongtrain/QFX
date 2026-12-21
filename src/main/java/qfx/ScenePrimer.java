package qfx;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;

/** Exercise the actual post chains on joining. With no valid
 * camera header these passes are identity. Never replace an active scene chain. */
final class ScenePrimer {
    // Submit real item layers in bounded batches on join. The reserved clock
    // 0xFEFFFF is discarded before vertex expansion and can never match a live raid cue.
    private static final String[] WARM={"sky","field","distant","district","citadel","ruin","ash","wave","trail"};
    private static final int OFF_CLIP=0xfeffff;
    private static final Map<UUID,Job> jobs=new HashMap<>();
    private static final class Job {
        final ServerPlayer player;
        final View view;
        final long start;
        long ready=-1;
        Job(ServerPlayer player,View view,long start){this.player=player;this.view=view;this.start=start;}
    }
    private static void mark(String where,ServerPlayer p){
        if(Qfx.QA&&p.getName().getString().equals("MinigameQA"))
            Qfx.LOG.info("prime {} utc={}",where,System.currentTimeMillis());
    }
    static void begin(ServerPlayer p){
        if(!Boolean.parseBoolean(System.getProperty("qfx.prime","true"))||Qfx.occupied(p))return;
        end(p,true);
        var view=new View(p);
        jobs.put(p.getUUID(),new Job(p,view,p.level().getServer().overworld().getGameTime()));
        mark("start",p);
        view.prime("live","shaded_high","eclipse_warm");
        view.put("body","eclipse/vesper",p.getEyePosition(),OFF_CLIP);
        view.put("shell","eclipse/veil",p.getEyePosition(),OFF_CLIP);
        // Off-clip primitive, sharing the standard item submission path.
        view.put("warm","prime",p.getEyePosition(),java.util.Collections.nCopies(TerrainField.WORDS,0));
    }
    static void end(ServerPlayer p,boolean send){
        var j=jobs.remove(p.getUUID());
        if(j==null)return;
        if(send&&j.player==p)j.view.close();
        mark("end",p);
    }
    static void tick(long now){
        for(var it=jobs.values().iterator();it.hasNext();){
            var j=it.next();
            var p=j.player;
            if(j.ready<0&&p.connection.hasClientLoaded()){
                j.ready=now;mark("loaded",p);
            }
            int age=j.ready<0?-1:(int)(now-j.ready);
            if(age>=28||now-j.start>128||now<j.start){
                j.view.close();it.remove();mark("end",p);
                continue;
            }
            if(age==8){
                j.view.prime("cast","shaded_show","eclipse_warm");mark("secondary",p);
            }else if(age==16){
                j.view.grade("eclipse_warm");mark("eclipse",p);
            }
            if(age==18){j.view.drop("body");j.view.drop("shell");}
            if(age>=4&&(age&1)==0){
                int index=(age-4)/2;
                if(index<WARM.length)j.view.put("ready"+index,"eclipse/"+WARM[index],p.getEyePosition(),OFF_CLIP);
                if(index>=3)j.view.drop("ready"+(index-3));
            }
        }
    }
    static void clear(){jobs.clear();}
}
