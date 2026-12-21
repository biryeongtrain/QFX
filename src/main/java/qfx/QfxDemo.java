package qfx;

import java.io.*;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.*;
import static net.minecraft.commands.Commands.*;
import static com.mojang.brigadier.arguments.IntegerArgumentType.*;
import static qfx.VisualApi.*;
import static qfx.Qfx.*;

public final class QfxDemo implements ModInitializer {
    private static final SurfacePreview live=new SurfacePreview();
    static final RaidAssets raidAssets=new RaidAssets();
    static TerrainProbes probes;
    private static final Map<UUID,Trial> sessions=new HashMap<>();
    private static final Set<ServerPlayer> recovering=Collections.newSetFromMap(new IdentityHashMap<>());
    static final Director director=new Director(new Director.Output(){
        public boolean valid(Key k,Viewer v){
            var t=sessions.get(v.id());
            return t!=null&&t.epoch==v.connectionEpoch()&&t.scene!=null&&t.scene.key().equals(k)&&t.p.level().dimension().equals(Quay.KEY);
        }
        public void start(Key k,Viewer v,long id,Object obj,long at,int remaining){sessions.get(v.id()).start(id,obj);}
        public void end(Key k,Viewer v,long id,End cause){if(valid(k,v))sessions.get(v.id()).end(id);}
    });
    private static long epoch,tickStart;
    private static final Map<Key,Long> samples=new HashMap<>();
    private static BufferedWriter log;
    private static final long[] times=new long[20];
    private static Plan02.Guard guard=new Plan02.Guard();
    private static boolean pressure;
    private static void leave(ServerPlayer p,boolean back){
        var t=sessions.get(p.getUUID());
        if(t!=null && t.p==p){t.close(back); effects().detach(p); sessions.remove(p.getUUID());}
    }
    private static int command(ServerPlayer p,String cmd,int val){
        if(VesperRaid.inArena(p)){p.sendSystemMessage(Component.literal("/vesper leave"));return 0;}
        if(QA && p.getName().getString().equals("MinigameQA"))LOG.info("mark {} {} tick={} utc={}",cmd,val,p.level().getServer().overworld().getGameTime(),System.currentTimeMillis());
        if(cmd.equals("leave")||cmd.equals("enter")){ScenePrimer.end(p,true);probes.detach(p,true);live.detach(p,true);}
        if(cmd.equals("pack")){
            if(packs.offer(p))return 1;
            p.sendSystemMessage(Component.literal("Polymer AutoHost 팩을 준비 중입니다."));return 0;
        }
        if(cmd.equals("leave")){
            EclipseStage.stop(p);
            if(!sessions.containsKey(p.getUUID()) && (p.level().dimension().equals(Quay.KEY)||p.level().dimension().equals(Quay.LEGACY))){
                var home=p.level().getServer().overworld();
                var safe=p.adjustSpawnLocation(home,home.getRespawnData().pos());
                p.teleportTo(home,safe.getX()+.5,safe.getY(),safe.getZ()+.5,Set.of(),0,0,false);
            }else leave(p,true);
            return 1;
        }
        Trial t=sessions.get(p.getUUID());
        if(cmd.equals("enter")&&t==null){
            var room=p.level().getServer().getLevel(Quay.KEY);
            if(room==null){p.sendSystemMessage(Component.literal("QFX • qfx:meridian 차원 없음"));return 0;}
            Quay.build(room);
            t=new Trial(p,++epoch);
            if(!p.teleportTo(room,0,64,8.6,Set.of(),180,0,false))return 0;
            sessions.put(p.getUUID(),t);
        }
        if(t==null&&cmd.equals("status")&&QA)return 1;
        if(t==null){p.sendSystemMessage(Component.literal("/qfx enter"));return 0;}
        switch(cmd){
            case "shadow" -> t.shadows=!t.shadows;
            case "sun" -> t.reverseSun=!t.reverseSun;
            case "banks" -> t.banks=!t.banks;
            case "ensemble" -> t.ensemble=val==0?(t.ensemble==1?4:1):val;
            case "qa_full" -> {t.forceFull=!t.forceFull;return 1;}
            case "warden" -> {t.swap(null);return 1;}
            case "high","safe","vanilla","show" -> t.choice=BudgetModel.Tier.valueOf(cmd.toUpperCase(Locale.ROOT));
            case "still" -> t.still=val;
            case "play" -> t.still=-1;
            case "miss" -> t.miss=!t.miss;
            case "quiet" -> t.quiet=!t.quiet;
            case "duel" -> {t.duel=!t.duel;t.still=-1;}
            case "sample" -> {
                var api=effects();
                var key=new Key(p.getUUID(),t.epoch,"qfx:meridian");
                var pos=new Point(-2.9,64,2.1);
                var sample=api.open(key,pos);
                long now=p.level().getServer().overworld().getGameTime();
                samples.put(key,now+24);
                sample.emit(new Cue(now,"qfx:stone_impact",now,24,pos,pos,new Point(0,1,0),263,List.of(api.viewer(p,Role.SOURCE))));
                return 1;
            }
            case "guard" -> {t.defend=p.level().getGameTime();return 1;}
            case "wide" -> {t.move(0,64,10.8,180,-4);return 1;}
            case "close" -> {t.move(1.9,64,5.55,161,-1);return 1;}
            case "side" -> {t.move(-3.7,64,3.1,-130,-2);return 1;}
            case "front" -> {t.move(0,64,8.6,180,0);return 1;}
            case "status" -> {LOG.info("QFX {} nodes={} stage={} frames={} packets={} guard={}",t.actual,t.view.count(),director.sceneCount(),t.still,t.view.packets,pressure);return 1;}
        }
        t.reset();return 1;
    }
    private static int probeMode(ServerPlayer p,String mode,int radius){
        if(VesperRaid.inArena(p))return 0;
        if(mode.equals("off")){if(live.active(p))return live.open(p,"wateroff",0,null);return probes.request(p,"off",0);}
        ScenePrimer.end(p,true);
        if(mode.startsWith("snapshot")||mode.equals("refresh")){
            live.detach(p,true);
            return probes.request(p,mode.equals("snapshotwater")?"water":mode.equals("snapshot")?"plane":"refresh",radius);
        }
        return live.open(p,mode.equals("watch")||mode.equals("plane")?"mirror":"live",radius,null);
    }
    public void onInitialize(){
        if(System.getProperty("qfx.enginePack")!=null)
            throw new IllegalStateException("Use the standalone engine for qfx.enginePack");
        Qfx.content=new Qfx.Content(){
            public String archive(){return "/qfx.zip";}
            public void load(byte[] bytes)throws IOException{
                raidAssets.load(bytes);
                probes=new TerrainProbes();
                probes.template(bytes);
            }
            public boolean reserved(ServerPlayer p){
                return sessions.containsKey(p.getUUID())||live.active(p)||VesperRaid.inArena(p);
            }
            public void beforeProjection(ServerPlayer p){ScenePrimer.end(p,true);}
            public boolean water(ServerPlayer p,Tracks.Zone zone){
                return "port:wet_quay".equals(zone.id())&&"quay-v2".equals(zone.bakeHash())
                    &&p.level().dimension().equals(Quay.KEY);
            }
        };
        CommandRegistrationCallback.EVENT.register((d,c,s)->{
            var root=literal("qfx").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            for(String name:"enter leave pack shadow sun banks ensemble warden safe vanilla high show play miss quiet duel guard sample wide close side front status".split(" "))
                root.then(literal(name).executes(ctx->command(ctx.getSource().getPlayerOrException(),name,0)));
            root.then(literal("ensemble").then(argument("actors",integer(1,ShadowSet.MAX))
                .executes(ctx->command(ctx.getSource().getPlayerOrException(),"ensemble",getInteger(ctx,"actors")))));
            if(QA)root.then(literal("ash").then(argument("pose",integer(0,15))
                .executes(ctx->EclipseStage.preview(ctx.getSource().getPlayerOrException(),getInteger(ctx,"pose")))));
            if(QA)root.then(literal("qa_light").then(argument("enabled",integer(0,1))
                .executes(ctx->EclipseStage.previewLighting(ctx.getSource().getPlayerOrException(),getInteger(ctx,"enabled")==1))));
            if(QA)root.then(literal("qa_tiles").executes(ctx->live.open(ctx.getSource().getPlayerOrException(),"verify",0,null)));
            if(QA)root.then(literal("qa_full").executes(ctx->command(ctx.getSource().getPlayerOrException(),"qa_full",0)));
            if(QA)for(boolean enabled:new boolean[]{true,false})
                root.then(literal(enabled?"qa_spread":"qa_burst")
                    .executes(ctx->SaveBudget.test(ctx.getSource().getServer(),enabled)));
            var cast=literal("cast").executes(ctx->live.open(ctx.getSource().getPlayerOrException(),"cast",0,null));
            for(String mode:List.of("off","toggle","reverse"))
                cast.then(literal(mode).executes(ctx->live.open(ctx.getSource().getPlayerOrException(),mode,0,null)));
            var add=literal("add").executes(ctx->live.open(ctx.getSource().getPlayerOrException(),"add",0,null));
            add.then(argument("model",com.mojang.brigadier.arguments.StringArgumentType.word())
                .then(argument("clip",com.mojang.brigadier.arguments.StringArgumentType.word()).executes(ctx->{
                    var clip=packs.rigs.find(ctx.getArgument("model",String.class),ctx.getArgument("clip",String.class));
                    return clip==null?0:live.open(ctx.getSource().getPlayerOrException(),"add",0,clip);
                })));
            cast.then(add);
            cast.then(argument("model",com.mojang.brigadier.arguments.StringArgumentType.word())
                .then(argument("clip",com.mojang.brigadier.arguments.StringArgumentType.word()).executes(ctx->{
                    var clip=packs.rigs.find(ctx.getArgument("model",String.class),ctx.getArgument("clip",String.class));
                    return clip==null?0:live.open(ctx.getSource().getPlayerOrException(),"cast",0,clip);
                })));
            root.then(cast);
            var probe=literal("probe").executes(ctx->live.open(ctx.getSource().getPlayerOrException(),"live",24,null));
            for(String mode:List.of("plane","watch","water","waterwatch","refresh","off","live","mirror","snapshot","snapshotwater")){
                var action=literal(mode).executes(ctx->probeMode(ctx.getSource().getPlayerOrException(),mode,20));
                if(!mode.equals("refresh")&&!mode.equals("off"))action.then(argument("radius",integer(6,32))
                    .executes(ctx->probeMode(ctx.getSource().getPlayerOrException(),mode,getInteger(ctx,"radius"))));
                probe.then(action);
            }
            root.then(probe);
            root.then(literal("rig").executes(ctx->{
                ctx.getSource().sendSuccess(()->Component.literal(String.join(", ",packs.rigs.names())),false);
                return packs.rigs.names().size();
            }).then(argument("model",com.mojang.brigadier.arguments.StringArgumentType.word())
                .then(argument("clip",com.mojang.brigadier.arguments.StringArgumentType.word()).executes(ctx->{
                    var p=ctx.getSource().getPlayerOrException();
                    var clip=packs.rigs.find(ctx.getArgument("model",String.class),ctx.getArgument("clip",String.class));
                    var t=sessions.get(p.getUUID());
                    if(t==null||clip==null){
                        p.sendSystemMessage(Component.literal("QFX • /qfx enter 이후 /qfx rig 목록을 확인하세요."));return 0;
                    }
                    t.swap(clip);
                    if(QA)LOG.info("mark {} tick={} utc={}",clip.model(),t.t0,System.currentTimeMillis());
                    return 1;
                }))));
            root.then(literal("still").then(argument("tick",integer(0,119)).executes(ctx->command(ctx.getSource().getPlayerOrException(),"still",getInteger(ctx,"tick")))));
            d.register(root);
            VesperRaid.register(d);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server->{
            try{
                SaveBudget.init();
                var stage=server.getLevel(Quay.KEY);
                if(stage!=null)Quay.build(stage);
                EclipseStage.create(server.getLevel(EclipseStage.KEY));
                if(QA){log=new BufferedWriter(new FileWriter("qfx-ticks.csv"));log.write("utc,tick,viewers,tier,age,mspt_ns,qfx_ns,nodes,packets,pressure,prev_vanilla_ns\n");}
            }catch(Exception e){LOG.error("QFX startup",e);}
        });
        ServerPlayConnectionEvents.JOIN.register((c,sender,server)->{
            // JOIN can precede the final insertion into the login level. Moving a player
            // inside it leaves an orphan in the old entity index on the next return.
            var player=c.getPlayer();
            if(Pilgrim.of(player).home!=null)recovering.add(player);
            ScenePrimer.begin(player);
            VesperRaid.welcome(player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((c,server)->{
            // Fabric's disconnect can run on a Netty channel thread. Never change the
            // party, boss bar, viewer maps, or world from that callback.
            boolean deferred=!server.isSameThread();
            server.execute(()->{
                ServerPlayer player=c.getPlayer();
                if(player.connection!=c)return;
                recovering.remove(player);
                if(QA&&VesperRaid.inArena(player))
                    LOG.info("VESPER detached {} deferred={} main={}",player.getPlainTextName(),deferred,server.isSameThread());
                VesperRaid.leave(player,false);
                EclipseStage.stop(player);live.detach(player,false);leave(player,false);
                ScenePrimer.end(player,false);probes.detach(player,false);
            });
        });
        ServerTickEvents.START_SERVER_TICK.register(s->{tickStart=System.nanoTime();SaveBudget.step(s);});
        ServerTickEvents.END_SERVER_TICK.register(QfxDemo::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{
            VesperRaid.shutdown();EclipseStage.reset();recovering.clear();
            for(Trial t:sessions.values())t.close(true);
            ScenePrimer.clear();live.clear();SaveBudget.init();sessions.clear();director.close();samples.clear();probes.close();guard=new Plan02.Guard();pressure=false;
            if(log!=null)try{log.close();log=null;}catch(IOException ignored){}
        });
    }
    private static void tick(MinecraftServer s){
        long begin=System.nanoTime(),now=s.overworld().getGameTime();
        if(!recovering.isEmpty()){
            for(var it=recovering.iterator();it.hasNext();){
                var p=it.next();
                if(s.getPlayerList().getPlayer(p.getUUID())!=p||p.isRemoved())continue;
                Pilgrim.of(p).restore(p);
                if(Pilgrim.of(p).home==null){
                    it.remove();
                    if(QA)LOG.info("VESPER home {} {} mode={}",p.getPlainTextName(),p.level().dimension().identifier(),p.gameMode());
                }
            }
        }
        ScenePrimer.tick(now);
        VesperRaid.tick(s,now);
        if(QA)EclipseStage.tick(now);
        Trial first=null;long packets=0;int nodes=0;
        for(var it=sessions.values().iterator();it.hasNext();){
            Trial t=it.next();
            if(s.getPlayerList().getPlayer(t.p.getUUID())!=t.p||!t.p.level().dimension().equals(Quay.KEY)){
                t.close(false);it.remove();continue;
            }
            if(first==null)first=t;
            t.tick(now,pressure);
        }
        live.tick(now,pressure);
        probes.tick(now,pressure);
        director.tick(now);
        if(!samples.isEmpty())samples.entrySet().removeIf(e->{
            if(now<e.getValue())return false;
            effects().stop(e.getKey());return true;
        });
        long end=System.nanoTime(),elapsed=end-tickStart;
        int idx=Math.floorMod(s.getTickCount(),20);
        times[idx]=elapsed;
        if(idx==19){
            long[] sorted=times.clone();Arrays.sort(sorted);
            pressure=guard.observe(sorted[18]/1e6);
        }
        if(log!=null)try{
            for(Trial t:sessions.values()){packets+=t.view.packets;nodes+=t.view.count();}
            int raid=VesperRaid.count();nodes+=VesperRaid.nodes();packets+=VesperRaid.packets();
            log.write(System.currentTimeMillis()+","+now+","+(sessions.size()+raid)+","+(first==null?(raid>0?"VESPER":"NONE"):first.actual)+","+(first==null?VesperRaid.time():now-first.t0)+","+elapsed+","+(end-begin)+","+nodes+","+packets+","+pressure+","+s.getTickTimesNanos()[Math.floorMod(s.getTickCount()-1,100)]+"\n");
            if(idx==19)log.flush();
        }catch(IOException e){LOG.warn("Tick log",e);log=null;}
    }
}
