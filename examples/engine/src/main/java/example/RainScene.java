package example;

import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import qfx.*;
import qfx.VisualApi.*;

/** Optional host example. No terrain changes. The operator supplies a target and an origin. */
public final class RainScene implements ModInitializer {
    private record Run(Tracks scene,long expires,OpticalPuzzle puzzle) {
        Run(Tracks scene,long expires){this(scene,expires,null);}
    }
    private final Map<ServerPlayer,Run> runs=new IdentityHashMap<>();
    private long generation;

    private void stop(ServerPlayer p){
        Run run=runs.remove(p);
        if(run!=null)run.scene().close();
    }
    private void play(ServerPlayer p,Point center,boolean water){
        stop(p);
        var fx=Qfx.effects(p.level().getServer());
        var key=new Key(UUID.randomUUID(),++generation,p.level().dimension().identifier().toString());
        var scene=fx.open(key,center);
        var audience=List.of(fx.viewer(p,Role.OBSERVER));
        long t=fx.now();
        int life=600;
        runs.put(p,new Run(scene,t+life));
        scene.play(new Tracks.Scope(1,t,life,audience),new Tracks.Surface(center,20,water));
        scene.rain(new Tracks.Scope(2,t,life,audience),center,263,2048);
        scene.motion(new Tracks.Scope(3,t,life,audience),
            new Point(center.x()-1.65,center.y(),center.z()),"warden","port:slash");
        scene.motion(new Tracks.Scope(4,t,life,audience),
            new Point(center.x()+1.65,center.y(),center.z()),"aster","hover");
        // A game should schedule damage independently. Here the cues alone have no gameplay effect.
        for(int i=0;i<5;i++){
            long hit=t+68+i*120;
            scene.impact(10+2*i,hit,center,263+i,audience);
            scene.wave(11+2*i,hit,center,6,audience);
        }
    }
    private void lamps(ServerPlayer p,Point center){
        stop(p);
        var fx=Qfx.effects(p.level().getServer());
        var scene=fx.open(new Key(UUID.randomUUID(),++generation,p.level().dimension().identifier().toString()),center);
        long now=fx.now();
        var viewers=List.of(fx.viewer(p,Role.OBSERVER));
        runs.put(p,new Run(scene,now+600));
        scene.play(new Tracks.Scope(1,now,600,viewers),new Tracks.Surface(center,20,true));
        scene.motion(new Tracks.Scope(2,now,600,viewers),center,"aster","hover");
        scene.light(new Tracks.Scope(3,now,600,viewers),new Tracks.Light(
            new Point(center.x()-2.4,center.y()+1.48,center.z()+1),0xff712c,8,1.3));
        scene.light(new Tracks.Scope(4,now,600,viewers),new Tracks.Light(
            new Point(center.x()+2.4,center.y()+2.7,center.z()+1),0x43cfff,8,1.8,
            Tracks.Shape.SPOT_WIDE,0,74));
    }
    // Stand at the desired origin. The game owns both the light and every caster.
    private void shadows(ServerPlayer p,Point at,String mode){
        stop(p);
        var fx=Qfx.effects(p.level().getServer());
        var key=new Key(UUID.randomUUID(),++generation,p.level().dimension().identifier().toString());
        var scene=fx.open(key,at);
        var audience=List.of(fx.viewer(p,Role.OBSERVER));
        long t=fx.now();
        int life=600;
        runs.put(p,new Run(scene,t+life));
        if(!mode.equals("wall")){
            scene.motion(new Tracks.Scope(1,t,life,audience),at,"warden","port:slash");
            if(mode.equals("duo"))scene.motion(new Tracks.Scope(2,t,life,audience),
                new Point(at.x()+2.9,at.y(),at.z()+.5),"aster","hover");
        }
        var left=new Point(at.x()-4,at.y()+3.5,at.z()-2.5);
        var right=new Point(at.x()+4,at.y()+3.5,at.z()-2.5);
        if(mode.equals("sweep")||mode.equals("duo")){
            for(int i=0;i<10;i++){
                var source=(i&1)==0?left:right;
                scene.moveLight(new Tracks.Scope(10+i,t+60*i,60,audience),
                    new Tracks.Light(source,0xff9946,13,2.5),(i&1)==0?right:left);
            }
        }else{
            if(!mode.equals("right"))scene.light(new Tracks.Scope(3,t,life,audience),
                new Tracks.Light(left,0xff9946,13,2.5));
            if(mode.equals("right")||mode.equals("pair"))scene.light(new Tracks.Scope(4,t,life,audience),
                new Tracks.Light(right,0x63caff,13,2.5));
        }
    }
    @Override public void onInitialize(){
        CommandRegistrationCallback.EVENT.register((dispatcher,context,selection)->{
            var command=Commands.literal("qfxexample").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            command.then(Commands.literal("caster").then(Commands.argument("entity",EntityArgument.entity()).executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();
                var run=runs.get(p);
                if(run==null)return 0;
                var fx=Qfx.effects(p.level().getServer());
                var scope=new Tracks.Scope(1000+(++generation),fx.now(),600,List.of(fx.viewer(p,Role.OBSERVER)));
                run.scene().caster(scope,EntityArgument.getEntity(ctx,"entity").getUUID());
                return 1;
            })));
            for(String side:List.of("left","right","reset","status")){
                var cmd=Commands.literal(side).executes(ctx->{
                    var p=ctx.getSource().getPlayerOrException();
                    var run=runs.get(p);
                    if(run==null||run.puzzle()==null)return 0;
                    if(!side.equals("status")&&!run.puzzle.control(side,Qfx.effects().now()))return 0;
                    ctx.getSource().sendSuccess(()->Component.literal(run.puzzle.status()),false);
                    return 1;
                });
                command.then(Commands.literal("turn").then(cmd));
            }
            for(String action:List.of("media","puzzle","puzzle_demo","prism","prism_water","prepare","water","mirror","lamps","left","right","sweep","duo","pair","wall","shadows_on","shadows_off","stats","safe","high","show","stop")){
                command.then(Commands.literal(action).executes(ctx->{
                    var source=ctx.getSource();
                    var player=source.getPlayerOrException();
                    var fx=Qfx.effects(source.getServer());
                    var pos=source.getPosition();
                    switch(action){
                        case "water","mirror" -> play(player,new Point(pos.x,pos.y,pos.z),action.equals("water"));
                        case "puzzle","puzzle_demo","prism","prism_water" -> {
                            stop(player);
                            var key=new Key(UUID.randomUUID(),++generation,player.level().dimension().identifier().toString());
                            var scene=fx.open(key,new Point(pos.x,pos.y,pos.z));
                            int life=6000;
                            try{
                                var game=new OpticalPuzzle(player,scene,fx.viewer(player,Role.TARGET),pos,fx.now(),life,action);
                                runs.put(player,new Run(scene,fx.now()+life,game));
                            }catch(RuntimeException e){scene.close();throw e;}
                        }
                        case "media" -> {
                            // Layer a camera and a dialogue over the same audience's world effects.
                            var media=Qfx.media(source.getServer());
                            var shot=kim.biryeong.minigamelib.cinematic.CinematicBuilder.scene("rain")
                                .dimension(player.level().dimension()).duration(280).letterbox()
                                .shot(0, keys -> keys.key(0,pos.x-2,pos.y+2.3,pos.z,196,8).fov(74).smooth()
                                    .key(150,pos.x,pos.y+1.6,pos.z,180,5).fov(56).smooth()
                                    .key(279,pos.x+2,pos.y+2.3,pos.z,164,8).fov(74))
                                .dialogue(18, d -> d.say("월광",null,"물결이 잦아들면, 빛은 어디에 남을까.")
                                    .color(0x8cdeff).duration(190));
                            if(media.music().catalog().playlists().containsKey("all"))shot.music(0,"all");
                            media.cinematics().play(shot.build(),List.of(player));
                        }
                        case "prepare" -> fx.prepare(player);
                        case "lamps" -> lamps(player,new Point(pos.x,pos.y,pos.z));
                        case "left","right","sweep","duo","pair","wall" ->
                            shadows(player,new Point(pos.x,pos.y,pos.z),action);
                        case "shadows_on","shadows_off" -> fx.chromaShadows(player,action.equals("shadows_on"));
                        case "show" -> fx.quality(player,BudgetModel.Tier.SHOW,false);
                        case "safe" -> fx.quality(player,BudgetModel.Tier.SAFE,true);
                        case "high" -> fx.quality(player,BudgetModel.Tier.HIGH,false);
                        case "stop" -> { Qfx.media(source.getServer()).cinematics().stop(player); stop(player); }
                    }
                    source.sendSuccess(()->Component.literal(player.getPlainTextName()+" "+fx.stats(player)),false);
                    return 1;
                }));
            }
            dispatcher.register(command);
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(runs.isEmpty())return;
            long now=server.overworld().getGameTime();
            runs.entrySet().removeIf(entry->{
                if(entry.getKey().isAlive()&&now<entry.getValue().expires()){
                    var game=entry.getValue().puzzle();
                    if(game!=null)game.tick(entry.getKey(),now);
                    return false;
                }
                entry.getValue().scene().close();
                return true;
            });
        });
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((p,from,to)->stop(p));
        ServerPlayerEvents.AFTER_RESPAWN.register((p,next,alive)->stop(p));
        ServerPlayConnectionEvents.DISCONNECT.register((c,server)->server.execute(()->stop(c.getPlayer())));
        ServerLifecycleEvents.SERVER_STOPPING.register(server->{
            runs.values().forEach(run->run.scene().close());
            runs.clear();
        });
    }
}
