package qfx;

import com.mojang.brigadier.CommandDispatcher;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.BossEvent.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.commands.Commands.literal;
import static qfx.Requiem.*;
import static java.lang.Math.*;

/** One public expedition in the isolated dimension per server. All calls run on the server thread. */
public final class VesperRaid {
    private static final Map<UUID,Seat> roster=new LinkedHashMap<>();
    private static final int BONE=0xf2dbbe,GOLD=0xffbf69,EMBER=0xff7145,JADE=0x72eece,ICE=0x95caff;
    private static VesperUi ui(){return QfxDemo.raidAssets.ui();}
    private static Requiem raid;
    private static EclipseStage stage;
    private static final int ARRIVALS_PER_TICK=5;
    private static ArrayDeque<Seat> waiting;
    private static ServerLevel voidArena;
    public static boolean emptyArena(ServerLevel level){return voidArena==level;}
    public static boolean defaultCourt(ServerLevel level){
        if(level.dimension()!=EclipseStage.KEY)return false;
        var generator=level.getChunkSource().getGenerator();
        if(!(generator instanceof net.minecraft.world.level.levelgen.FlatLevelSource))return false;
        var biomes=generator.getBiomeSource().possibleBiomes();
        return biomes.size()==1&&biomes.iterator().next().is(net.minecraft.world.level.biome.Biomes.THE_VOID);
    }
    private static ServerBossEvent boss;
    private static long onset,finish;
    private static int serial,act;
    private static String bed;
    private static net.minecraft.world.scores.PlayerTeam veil;
    public static void track(ServerPlayer actor,ServerPlayer viewer,boolean seen){
        if(raid==null||actor==viewer)return;
        var a=get(actor);
        if(a!=null&&a.kit!=null&&(!seen||get(viewer)!=null))a.kit.track(viewer,seen);
    }
    private static final class Seat {
        final ServerPlayer p;
        Role role;
        boolean shift,swap;
        EclipseStage stage;
        Vestments kit;
        Fighter f;
        int slot,priorHp,hintUntil,nextFx;
        String hint="";
        VesperUi.Belt shown;
        Component lastHud;
        int refresh;
        String caption,scene;
        int glint;
        void animateTitle(){
            if(caption==null)return;
            p.connection.send(new ClientboundSetSubtitleTextPacket(ui().subtitle(caption,scene,++glint)));
            if(glint==36)caption=null;
        }
        void show(String hint,int tint){
            int cover=VesperUi.Belt.cover(p.getMaxHealth(),p.getAbsorptionAmount(),p.getArmorValue());
            var next=VesperUi.Belt.project(raid,f,hint,tint,cover);
            if(!next.equals(shown)){
                shown=next;lastHud=ui().fighter(next);
            }else if(raid.tick<refresh)return;
            p.sendOverlayMessage(lastHud);
            refresh=raid.tick+20;
        }
        double anchorX,anchorZ;
        Seat(ServerPlayer p,Role r){this.p=p;role=r;}
        String name(){return p.getPlainTextName();}
        void hint(String s){hint=s;hintUntil=raid.tick+16;}
    }
    private static Seat get(ServerPlayer p){
        Seat seat=roster.get(p.getUUID());
        return seat!=null&&seat.p==p?seat:null;
    }
    private static boolean field(ServerPlayer p){return p.level().dimension().equals(EclipseStage.KEY);}
    public static boolean inArena(ServerPlayer p){return raid!=null&&field(p)&&get(p)!=null;}
    static int count(){return raid==null?0:roster.size();}
    static int nodes(){int n=stage==null?0:stage.view.count();if(raid!=null)for(var s:roster.values())if(s.stage!=null)n+=s.stage.view.count();return n;}
    static long packets(){long n=stage==null?0:stage.view.packets;if(raid!=null)for(var s:roster.values())if(s.stage!=null)n+=s.stage.view.packets;return n;}
    static int time(){return raid==null?0:raid.tick;}
    private static MutableComponent line(String s,int color){return Component.literal(s).withColor(color);}
    private static void say(ServerPlayer p,String msg){
        p.sendSystemMessage(ui().chat("잔광   ",GOLD).append(ui().chat(msg,BONE)));
    }
    private static int fail(ServerPlayer p,String msg){say(p,msg);return 0;}
    private static void party(String msg){for(var seat:roster.values())say(seat.p,msg);}
    private static void title(ServerPlayer p,String key,String sub){
        int hold=switch(key){case "arrival"->46;case "dawn","ashes"->54;case "fallen"->24;default->15;};
        p.connection.send(new ClientboundSetTitlesAnimationPacket(hold>40?11:4,hold,hold>40?17:10));
        var seat=get(p);
        seat.caption=hold>40?sub:null;
        seat.scene=key;seat.glint=0;
        p.connection.send(new ClientboundSetSubtitleTextPacket(ui().subtitle(sub,key,hold>40?0:-1)));
        p.connection.send(new ClientboundSetTitleTextPacket(ui().title(key)));
    }
    static final boolean OPEN=Qfx.QA||Boolean.getBoolean("qfx.openTest");
    private static final boolean ONLY=OPEN&&Boolean.getBoolean("qfx.publicOnly");
    private static final Muster<Seat> pool=new Muster<>(Integer.getInteger("qfx.openMin",2));
    private static final int[] MUSIC_TICKS={0,1440,1200,960};
    private static MutableComponent action(String title,String command){
        return click(ui().button(title),command);
    }
    private static MutableComponent textAction(String title,String command,int color){
        return click(line("["+title+"]",color),command);
    }
    private static MutableComponent click(MutableComponent label,String command){
        return label.withStyle(st->st.withClickEvent(new ClickEvent.RunCommand("/vesper "+command)));
    }
    static void welcome(ServerPlayer p){
        if(!OPEN)return;
        p.sendSystemMessage(line("잔광의 장례   ",GOLD).append(line("검은 해의 종지기   ",BONE))
            .append(action("공개 원정 참가","menu")));
    }
    private static int chat(ServerPlayer p){
        if(!OPEN)return help(p);
        p.sendSystemMessage(line("공개 원정  ·  "+pool.minimum()+"~30명  ·  직업을 눌러 참가하세요.",BONE));
        p.sendSystemMessage(textAction("칼날 · 단죄","open blade",EMBER).append("  ")
            .append(textAction("수문 · 도발과 결계","open guard",ICE)).append("  ")
            .append(textAction("성가 · 광역 치유","open cantor",JADE)));
        var row=textAction("현황","status",GOLD).append("  ").append(textAction("취소 · 귀환","leave",BONE))
            .append("  ").append(textAction("조작법","help",BONE)).append("  ").append(textAction("음악 전환","music",GOLD));
        p.sendSystemMessage(row);
        return 1;
    }
    // Opening a selector never reserves a seat. Only a click submits the choice.
    private static final int MENU_WAIT=20*120;
    private enum Display { SHOWN, WAITING, SKIPPED }
    private static final Map<ServerPlayer,Long> requests=new IdentityHashMap<>();
    private static boolean eligible(ServerPlayer p){
        return mobile(p)&&get(p)==null&&(OPEN||raid==null);
    }
    private static boolean canDisplay(ServerPlayer p){
        return p.containerMenu instanceof RoleMenu||
            (p.containerMenu==p.inventoryMenu&&p.inventoryMenu.getCarried().isEmpty());
    }
    private static boolean display(ServerPlayer p){
        Seat ticket=pool.get(p.getUUID());
        return RoleMenu.open(p,ticket!=null&&ticket.p==p?ticket.role:null);
    }
    private static Display request(ServerPlayer p){
        if(!eligible(p))return Display.SKIPPED;
        if(canDisplay(p)){
            requests.remove(p);
            return display(p)?Display.SHOWN:Display.SKIPPED;
        }
        requests.put(p,p.level().getServer().overworld().getGameTime()+MENU_WAIT);
        return Display.WAITING;
    }
    private static void deliver(MinecraftServer server,long now){
        if(requests.isEmpty())return;
        for(var it=requests.entrySet().iterator();it.hasNext();){
            var r=it.next();
            ServerPlayer p=r.getKey();
            if(now>=r.getValue()||server.getPlayerList().getPlayer(p.getUUID())!=p||!eligible(p)){
                it.remove();
            }else if(canDisplay(p)){
                it.remove();
                display(p);
            }
        }
    }
    private static int invite(CommandSourceStack sender,Collection<ServerPlayer> targets){
        int shown=0,pending=0;
        for(ServerPlayer p:targets)switch(request(p)){
            case SHOWN -> shown++;
            case WAITING -> pending++;
            case SKIPPED -> {}
        }
        int skipped=targets.size()-shown-pending;
        var receipt=Component.literal("직업 선택  ·  열림 "+shown+"  ·  준비 중 "+pending+"  ·  제외 "+skipped);
        sender.sendSuccess(()->receipt,false);
        return shown+pending;
    }
    private static int menu(ServerPlayer p){
        return switch(request(p)){
            case SHOWN -> 1;
            case WAITING -> {say(p,"다른 창이 닫히면 직업 선택창이 열립니다.");yield 1;}
            case SKIPPED -> chat(p);
        };
    }
    static void choose(ServerPlayer p,Role role){
        if(!eligible(p)){fail(p,"지금은 직업을 선택할 수 없습니다.");return;}
        int result=OPEN?enlist(p,role,true):join(p,role);
        if(result>0)p.connection.send(new ClientboundSoundPacket(SoundEvents.UI_BUTTON_CLICK,SoundSource.PLAYERS,
            p.getX(),p.getY(),p.getZ(),.3f,1f,p.level().getGameTime()));
    }
    private static boolean mobile(ServerPlayer p){
        return !p.isSpectator()&&p.isAlive()&&!p.isRemoved()&&!p.isSleeping()&&!p.isPassenger()&&!field(p)
            &&!Qfx.occupied(p)&&Pilgrim.of(p).home==null;
    }
    private static int enlist(ServerPlayer p,Role role,boolean fromMenu){
        if(!OPEN)return fail(p,"공개 모집이 열리지 않았습니다.");
        if(get(p)!=null||!mobile(p))return fail(p,"기존 원정이나 장면을 먼저 종료하세요.");
        requests.remove(p);
        var seat=new Seat(p,role);
        if(!pool.enter(p.getUUID(),seat,p.level().getServer().overworld().getGameTime()))
            return fail(p,"다음 원정도 만석입니다. 잠시 뒤 다시 지원하세요.");
        // The live queue already confirms the selection. Leave the space over it clear.
        if(fromMenu)return 1;
        say(p,role.label+"  ·  "+(raid!=null?"다음 원정 대기":"공개 원정 지원 완료")+"  ·  운영자 출발 대기");
        p.sendSystemMessage(action("역할 변경","menu").append("  ").append(action("참가 취소","leave")));
        return 1;
    }
    private static boolean eligibleForLaunch(MinecraftServer server,Seat seat){
        var p=seat.p;
        return server.getPlayerList().getPlayer(p.getUUID())==p&&!p.hasDisconnected()&&mobile(p);
    }
    private static List<Seat> participants(MinecraftServer server,long now){
        var group=pool.snapshot(now,s->eligibleForLaunch(server,s));
        for(Seat s:group.expired())if(server.getPlayerList().getPlayer(s.p.getUUID())==s.p){
            s.p.sendOverlayMessage(Component.empty());
            say(s.p,"대기 만료 또는 이동 불가  ·  /vesper 로 다시 지원하세요.");
        }
        return group.members();
    }
    private static void muster(MinecraftServer server,long now){
        if(pool.empty()||now%10!=0)return;
        var members=participants(server,now);
        int guard=0,cantor=0;
        for(Seat s:members){if(s.role==Role.GUARD)guard++;if(s.role==Role.CANTOR)cantor++;}
        String when=!roster.isEmpty()?"다음 원정 대기":members.size()<pool.minimum()?"최소 "+pool.minimum()+"명":"출발 대기";
        for(Seat s:members)s.p.sendOverlayMessage(ui().muster(s.role,members.size(),guard,cantor,when));
    }
    public static void refreshHand(ServerPlayer p){
        Seat s=get(p);if(s!=null&&s.kit!=null)s.kit.hand(true);
    }
    private static int help(ServerPlayer p){
        if(OPEN)say(p,"공개 원정   /vesper   ·   음악 켜기 / 끄기   /vesper music");
        if(!ONLY)say(p,"잔광의 장례   /vesper join blade | guard | cantor");
        say(p,"칼날  강타   ·   수문  결계와 도발   ·   성가  범위 치유");
        if(OPEN)say(p,"직업 선택으로 참가  ·  운영자가 /vesper start 로 출발");
        if(!ONLY)say(p,"정식 원정  ·  파티장 /vesper start (20~30인)");
        say(p,"보스를 조준해 좌클릭  ·  Shift 회피  ·  F 기술  ·  Shift+F 성수  ·  쓰러진 동료 옆에 서서 구조");
        say(p,"/vesper status • record • leave");
        return 1;
    }
    static void register(CommandDispatcher<CommandSourceStack> d){
        var root=literal("vesper").executes(c->menu(c.getSource().getPlayerOrException()));
        root.then(literal("roles").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .executes(c->invite(c.getSource(),c.getSource().getServer().getPlayerList().getPlayers()))
            .then(Commands.argument("players",EntityArgument.players())
                .executes(c->invite(c.getSource(),EntityArgument.getPlayers(c,"players")))));
        root.then(literal("chat").executes(c->chat(c.getSource().getPlayerOrException())));
        root.then(literal("menu").executes(c->menu(c.getSource().getPlayerOrException())));
        if(OPEN){
            var open=literal("open").executes(c->menu(c.getSource().getPlayerOrException()));
            for(Role r:Role.values())open.then(literal(r.name().toLowerCase(Locale.ROOT)).executes(c->enlist(c.getSource().getPlayerOrException(),r,false)));
            root.then(open);
        }
        var join=literal("join").executes(c->join(c.getSource().getPlayerOrException(),Role.BLADE));
        for(Role r:Role.values())join.then(literal(r.name().toLowerCase(Locale.ROOT)).executes(c->join(c.getSource().getPlayerOrException(),r)));
        root.then(join);
        var start=literal("start").executes(c->start(c.getSource()));
        if(ONLY)start.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        root.then(start);
        for(String command:List.of("status","leave","record","help","flask","skill","music"))
            root.then(literal(command).executes(c->run(c.getSource().getPlayerOrException(),command)));
        d.register(root);
    }
    private static int join(ServerPlayer p,Role r){
        if(ONLY)return menu(p);
        if(pool.get(p.getUUID())!=null||(!pool.empty()&&roster.isEmpty()))return fail(p,"공개 모집 중입니다. /vesper 로 지원하세요.");
        if(raid!=null)return fail(p,"전투 중입니다. 종료 후 입장하세요.");
        if(!mobile(p))return fail(p,"지금은 전투실로 이동할 수 없습니다.");
        if(get(p)==null&&roster.size()>=30)return fail(p,"30인 정원에 도달했습니다.");
        requests.remove(p);
        roster.put(p.getUUID(),new Seat(p,r));
        say(p,r.label+"  ·  "+roster.size()+"/30  ·  출발 대기");
        if(roster.size()==1)say(p,"파티장입니다. 정식 출정은 /vesper start (20~30인)");
        return 1;
    }
    private static String duration(int ticks){
        int seconds=ticks/20;
        return seconds/60+"분 "+seconds%60+"초";
    }
    private static int run(ServerPlayer p,String cmd){
        Seat s=get(p);
        switch(cmd){
            case "help" -> {return help(p);}
            case "music" -> {
                var book=Pilgrim.of(p);book.muted=!book.muted;
                if(s!=null&&s.stage!=null&&bed!=null){
                    if(book.muted)stop(p);
                    else if(finish==0)sound(p,bed,.90f,1,true);
                }
                say(p,book.muted?"레이드 음악 끔":"레이드 음악 켬");
                return 1;
            }
            case "record" -> {
                var book=Pilgrim.of(p);
                if(OPEN)say(p,"공개 원정 토벌 "+book.openClears+"회");
                say(p,book.clears==0?"정식 원정 기록 없음":"새벽을 지킨 자  ·  토벌 "+book.clears+"회  ·  최고 "+duration(book.best));
                return 1;
            }
            case "status" -> {
                if(OPEN&&(!pool.empty()||roster.isEmpty())){
                    Seat ticket=pool.get(p.getUUID());
                    say(p,"공개 모집 "+pool.size()+"/30  ·  "+(ticket!=null?ticket.role.label+"  ·  출발 대기  ·  /vesper leave 로 취소":"/vesper 로 직업 선택"));
                    if(roster.isEmpty())return 1;
                }
                if(roster.isEmpty())return fail(p,"첫 지원자 모집 중  ·  /vesper join");
                if(raid!=null)say(p,"제"+raid.phase+"악장  ·  생존 "+raid.live()+"/"+raid.size+"  ·  구조 "+raid.sand+"회 남음");
                else say(p,"파티장 "+leader().name()+"  ·  출발 대기 "+roster.size()+"/30");
                return 1;
            }
        }
        if(cmd.equals("leave")&&requests.remove(p)!=null&&pool.get(p.getUUID())==null){say(p,"직업 선택 요청을 취소했습니다.");return 1;}
        if(cmd.equals("leave")&&pool.get(p.getUUID())!=null){leave(p,true);say(p,"공개 원정 참가 취소");return 1;}
        if(s==null)return fail(p,OPEN?"먼저 /vesper 로 참여하세요.":"먼저 /vesper join 으로 참가하세요.");
        if(cmd.equals("leave")){leave(p,true);return 1;}
        if(raid!=null){
            if(inArena(p)&&cmd.equals("flask")){flask(p);return 1;}
            if(inArena(p)&&cmd.equals("skill")){skill(p);return 1;}
            return fail(p,"이미 전투 중입니다.");
        }
        return 0;
    }
    private static Seat leader(){return roster.values().iterator().next();}
    private static int reject(CommandSourceStack source,String message){
        source.sendFailure(Component.literal(message));return 0;
    }
    private static int start(CommandSourceStack source){
        if(raid!=null)return reject(source,"이미 전투 중입니다.");
        MinecraftServer server=source.getServer();
        boolean operator=Commands.<CommandSourceStack>hasPermission(Commands.LEVEL_GAMEMASTERS).test(source);
        if(OPEN&&roster.isEmpty()){
            if(!operator)return reject(source,"운영자만 공개 원정을 시작할 수 있습니다.");
            // Use the roster at the command, not the last ten-tick HUD refresh.
            var members=participants(server,server.overworld().getGameTime());
            if(members.size()<pool.minimum())
                return reject(source,"공개 원정 최소 "+pool.minimum()+"명  ·  현재 "+members.size()+"명  ·  직업 선택을 기다려 주세요.");
            return begin(source,members,true);
        }
        if(roster.isEmpty())return reject(source,"참가자가 없습니다.");
        if(!operator&&source.getPlayer()!=leader().p)return reject(source,"파티장 "+leader().name()+" 님만 시작할 수 있습니다.");
        var members=roster.values().stream().filter(s->eligibleForLaunch(server,s)).toList();
        if(members.isEmpty())return reject(source,"입장 가능한 파티원이 없습니다.");
        if(members.size()<20)return reject(source,"정식 출정 최소 20명  ·  현재 "+members.size()+"명");
        return begin(source,members,false);
    }
    private static int begin(CommandSourceStack source,List<Seat> members,boolean open){
        var world=source.getServer().getLevel(EclipseStage.KEY);
        if(world==null)return reject(source,"qfx:vesper 차원이 없습니다.");
        var party=members.stream().map(s->s.role).toList();
        raid=new Requiem(party,open,world.getRandom().nextLong());
        raid.path=QfxDemo.raidAssets.path();
        // Commit only after construction succeeds. Later choices belong to the next group.
        roster.clear();
        for(Seat seat:members){
            var id=seat.p.getUUID();
            if(open)pool.remove(id,seat);
            roster.put(id,seat);
        }
        source.sendSuccess(()->Component.literal((open?"공개 원정":"정식 원정")+" 출발  ·  "+members.size()+"명"),false);
        if(open)Qfx.LOG.info("VESPER public size={} utc={}",raid.size,System.currentTimeMillis());
        if(defaultCourt(world))voidArena=world;
        serial=act=0;finish=0;bed=null;
        boss=new ServerBossEvent(UUID.randomUUID(),ui().boss(raid),BossBarColor.YELLOW,BossBarOverlay.NOTCHED_20);
        waiting=new ArrayDeque<>(roster.values());
        int i=0;
        for(Seat s:waiting){
            s.slot=i;s.f=raid.members.get(i++);s.priorHp=s.f.hp;
        }
        // Start timing before the first transfer, including the entire arrival window.
        Qfx.LOG.info("VESPER begin size={} mode={} hp={} utc={}",raid.size,open?"public":"ranked",raid.hp,System.currentTimeMillis());
        return 1;
    }
    private static void admit(MinecraftServer server,long now){
        var world=server.getLevel(EclipseStage.KEY);
        if(roster.size()!=raid.size||world==null){party("입장이 중단되어 귀환합니다.");clear();return;}
        int count=min(ARRIVALS_PER_TICK,waiting.size());
        var viewers=new ArrayList<ServerPlayer>(count);
        for(int index=0;index<count;index++){
            Seat s=waiting.removeFirst();
            ServerPlayer pl=s.p;
            int i=s.slot;
            var f=s.f;
            if(field(pl)||pl.isPassenger()||pl.isSleeping()||Qfx.occupied(pl)||Pilgrim.of(pl).home!=null){
                party("입장 도중 상태가 바뀌어 귀환합니다.");clear();return;
            }
            s.kit=new Vestments(pl,s.role);
            Pilgrim.of(pl).home=Pilgrim.Home.at(pl);
            pl.stopUsingItem();pl.closeContainer();pl.setDeltaMovement(Vec3.ZERO);pl.resetFallDistance();
            QfxDemo.probes.detach(pl,true);
            double alpha=i*2*PI/raid.size,r=i%2==0?15:16.5;
            double x=sin(alpha)*r,z=cos(alpha)*r;
            if(!pl.teleportTo(world,x,64,z,Set.of(),(float)(180-toDegrees(alpha)),-10,false)){
                party("입장이 중단되어 귀환합니다.");clear();return;
            }
            pl.setGameMode(GameType.ADVENTURE);
            f.x=x;f.z=z;s.stage=new EclipseStage(pl);s.kit.hand(true);
            hud(s); // Same server tick as the transfer, including the first group of five.
            boss.addPlayer(pl);
            if(Qfx.QA)Qfx.LOG.info("VESPER seat {} {} {} {}",s.name(),i,f.team,s.role);
            viewers.add(pl);
        }
        if(stage==null){
            stage=new EclipseStage(viewers);
            long launch=now+Math.ceilDiv(waiting.size(),ARRIVALS_PER_TICK);
            stage.cue(Move.INTRO,Flight.HOME,false,launch,List.of(),-1,0);
        }else for(var viewer:viewers)stage.view.watch(viewer);
        if(!waiting.isEmpty())return;
        waiting=null;
        veil=Vestments.veil(roster.values().stream().map(a->a.p).toList());
        cue(now);
        if(Qfx.QA)Qfx.LOG.info("VESPER assembled {} utc={}",raid.size,System.currentTimeMillis());
    }

    private static Identifier track(String id){return Identifier.parse("qfx:vesper."+id);}
    private static void sound(ServerPlayer p,String id,float volume,float pitch,boolean music){
        var event=SoundEvent.createFixedRangeEvent(track(id),128);
        p.connection.send(new ClientboundSoundPacket(Holder.direct(event),music?SoundSource.MUSIC:SoundSource.PLAYERS,
            p.getX(),p.getY(),p.getZ(),volume,pitch,raid.tick));
    }
    private static void stop(ServerPlayer p){
        if(bed!=null)p.connection.send(new ClientboundStopSoundPacket(track(bed),SoundSource.MUSIC));
    }
    private static void music(String key){
        for(var seat:roster.values()){stop(seat.p);if(!Pilgrim.of(seat.p).muted)sound(seat.p,key,.90f,1,true);}
        bed=key;musicTime=leader().p.level().getServer().overworld().getGameTime();
    }
    private static void cue(long now){
        serial=raid.serial;onset=now;
        var marks=raid.marks.stream().map(m->new Vec3(m.x(),64,m.z())).toList();
        if(act!=raid.phase){
            act=raid.phase;music("act"+act);
            boss.setColor(act==1?BossBarColor.YELLOW:act==2?BossBarColor.RED:BossBarColor.PURPLE);
        }
        if(Qfx.QA)Qfx.LOG.info("VESPER move {} {} {} {} {} {} {}",raid.tick,raid.move,raid.direction,raid.phase,raid.hp,raid.live(),System.currentTimeMillis());
        if(Qfx.QA){
            int slot=raid.target();
            Fighter f=slot<0?null:raid.members.get(slot);
            Qfx.LOG.info("VESPER route {} {} {} {} {} {} {} {} {} {} {}",raid.tick,raid.move,
                raid.flight.x(),raid.flight.z(),raid.direction,raid.flight.units(),slot,
                raid.zoneX,raid.zoneZ,f==null?0:f.x,f==null?0:f.z);
        }
        stage.cue(raid.move,raid.flight,act>=2,now,marks,raid.source,raid.sourceFrame);
        if(raid.move==Move.BROKEN)stage.burst(EclipseStage.O.add(raid.rootX,1.4,raid.rootZ),now);
        for(Seat s:roster.values()){
            s.stage.shell(stage,raid,s.f);
            var p=s.p;
            switch(raid.move){
                case INTRO -> {
                    String kind=raid.open?"공개 원정":"정식 원정";
                    title(p,"arrival",kind+" · "+raid.size+"인 · "+s.role.label+" · "+BELLS[s.f.team]+"쪽 종");
                    sound(p,"bronze",.95f,.84f,false);
                }
                case SEALS -> {
                    title(p,raid.posts==4?"four":"seal",BELLS[s.f.team]+"쪽  ·  파란 원에 "+raid.required+"명씩 2초");
                    sound(p,"bronze",1,.92f,false);
                }
                case RISE -> {
                    title(p,"rise",raid.lit()==raid.posts?"종이 공명합니다":"봉인에 금이 갔습니다");
                    sound(p,"bronze",1,.65f,false);
                }
                case KNELL -> {
                    title(p,"knell","각성 전에 방벽을 깨세요");
                    sound(p,"bronze",1,.73f,false);
                }
                case BROKEN -> {
                    sound(p,"shatter",.93f,1,false);
                }
                case PURSUIT -> sound(p,"wind",.32f,.68f,false);
                case DEATH -> sound(p,"bronze",1,.72f,false);
                default -> sound(p,"wind",.54f,raid.move==Move.RETURN?1.3f:.93f,false);
            }
        }
        bar();
    }
    private static void bar(){
        var m=raid.move;
        boss.setName(ui().boss(raid));
        boss.setProgress(m==Move.KNELL?(float)raid.shields/raid.breakMax:(float)raid.hp/raid.maxHp);
    }
    private static String bearing(Seat s,double x,double z){
        int sector=(int)round((atan2(-x,z)-toRadians(s.p.getYRot()))*4/PI)&7;
        return "↑↗→↘↓↙←↖".charAt(sector)+" "+round(hypot(x,z))+"m";
    }
    private static Seat fallen(Seat s){
        if(raid.sand==0||raid.live()==roster.size())return null;
        Seat best=null;double distance=Double.MAX_VALUE;
        for(var a:roster.values())if(!a.f.alive()){
            double d=hypot(s.f.x-a.f.x,s.f.z-a.f.z);
            if(d<distance){best=a;distance=d;}
        }
        return best;
    }
    private static void hud(Seat s){
        Fighter f=s.f;
        if(!f.alive()){
            s.show(raid.sand>0?"구조 대기  ·  진행 "+f.rescue+"  ·  남은 불씨 "+raid.sand:"불씨 소진  ·  동료의 전투를 지켜봅니다",ICE);return;
        }
        if(raid.move==Move.INTRO&&raid.tick<86){
            s.show(BELLS[f.team]+"쪽 종 담당",GOLD);return;
        }
        Seat down=fallen(s);
        String hint;int color=ICE;
        if(raid.move==Move.SEALS){
            int n=f.team;var at=POSTS[n];
            hint=BELLS[n]+bearing(s,at.x()-f.x,at.z()-f.z)+" "+(raid.charge[n]*5/2)+"%";
        }else if(down!=null&&f.nearby(down.f,2.5)){
            hint="구조 중  "+down.name().substring(0,min(4,down.name().length()));
        }else if(down!=null&&raid.tick%60<26&&raid.target()!=s.slot){
            hint="구조 "+bearing(s,down.f.x-f.x,down.f.z-f.z);
        }else if(raid.tick<s.hintUntil){hint=s.hint;color=hint.startsWith("−")?EMBER:GOLD;}
        else if(raid.tick>ENRAGE-600){hint="종말 "+(ENRAGE-raid.tick+19)/20;color=EMBER;}
        else {
            double x=raid.bossX-f.x,z=raid.bossZ-f.z;
            boolean marked=raid.target()==s.slot;
            String tag=f.wardUntil>raid.tick?"◇ ":f.dodgeUntil>raid.tick?"» ":"";
            hint=tag+(marked?"표적 ":"")+bearing(s,x,z);color=marked?EMBER:BONE;
        }
        s.show(hint,color);
    }
    public static void punch(ServerPlayer p){
        Seat seat=get(p);if(seat==null||raid==null||waiting!=null)return;
        var f=seat.f;var v=p.getLookAngle();
        int hit=raid.strike(f,v.x,v.z);
        if(hit>0){
            seat.hint(f.combo+"연격  +"+hit);
            if(Qfx.QA&&p.getPlainTextName().equals("MinigameQA"))Qfx.LOG.info("VESPER player hit {} combo={} damage={}",seat.role,f.combo,hit);
            sound(p,"edge",.59f,.87f+.11f*f.combo,false);
            stage.swing(p.position(),v,f.combo,seat.role.ordinal());
            stage.lamps.hit(EclipseStage.O.add(raid.bossX,Math.max(1.,raid.bossY),raid.bossZ),
                seat.role.ordinal(),p.level().getServer().overworld().getGameTime(),false);
            if(raid.tick>=seat.nextFx){
                seat.nextFx=raid.tick+8;
                seat.stage.hit(new Vec3(raid.bossX,64+raid.bossY-2.68,raid.bossZ),p.level().getServer().overworld().getGameTime(),f.combo,seat.role.ordinal());
            }
        }else if(raid.vulnerable()&&raid.tick>=f.swingReady&&!raid.aim(f,v.x,v.z)){
            seat.hint(hypot(f.x-raid.bossX,f.z-raid.bossZ)>f.role.reach?"사거리 밖":"종지기를 조준");
        }
    }
    // 26.3 can deliver swap before the input packet that sets Shift on the same client tick.
    public static void swap(ServerPlayer p){
        var s=get(p);
        if(s!=null&&raid!=null&&waiting==null)s.swap=true;
    }
    public static void skill(ServerPlayer p){
        Seat s=get(p);if(s==null||raid==null||waiting!=null)return;
        if(p.getLastClientInput().shift()){flask(p);return;}
        Vec3 v=p.getLookAngle();
        if(!raid.skill(s.f,v.x,v.z))return;
        String name=switch(s.role){case BLADE->"단죄";case GUARD->"강철 결계";case CANTOR->"치유의 화음";};
        s.hint(name);
        if(Qfx.QA&&p.getPlainTextName().equals("MinigameQA"))Qfx.LOG.info("VESPER skill {}",s.role);
        long now=p.level().getServer().overworld().getGameTime();
        stage.lamps.hit(s.role==Role.BLADE?EclipseStage.O.add(raid.bossX,raid.bossY,raid.bossZ):
            p.position().add(0,1.4,0),s.role.ordinal(),now,true);
        sound(p,s.role==Role.BLADE?"shatter":"choir",.7f,1,false);
        if(s.role==Role.BLADE)s.stage.burst(EclipseStage.O.add(raid.bossX,raid.bossY,raid.bossZ),now);
        else for(var a:roster.values())if(a.f.alive()&&a.f.nearby(s.f,s.role==Role.GUARD?6.5:8)){
            a.stage.boon(p.position(),now,s.role==Role.CANTOR);
            if(a!=s)a.hint(name);
        }
    }
    public static void flask(ServerPlayer p){
        Seat s=get(p);
        if(s!=null&&raid!=null&&waiting==null&&raid.sip(s.f)){
            sound(p,"choir",.54f,1.32f,false);s.hint("성수");
            s.stage.boon(p.position(),p.level().getServer().overworld().getGameTime(),true);
        }
    }

    private static void poll(Seat s){
        var p=s.p;var f=s.f;
        if(s.swap){s.swap=false;skill(p);s.kit.hand(true);}
        double r=hypot(p.getX(),p.getZ());
        if(!f.alive()){
            if(hypot(p.getX()-s.anchorX,p.getZ()-s.anchorZ)>.65||abs(p.getY()-64)>1)
                p.teleportTo(s.anchorX,64,s.anchorZ);
            return;
        }
        if(r>21.35||p.getY()<63||p.getY()>68){
            double scale=r<.1?0:min(1,18.7/r);
            p.teleportTo(p.getX()*scale,64,p.getZ()*scale);
            raid.hurt(f,30,false);s.hint("경계 이탈");
        }
        f.track(p.getX(),p.getZ());
        var input=p.getLastClientInput();
        if(input.shift()&&!s.shift&&raid.roll(f)){
            double ahead=(input.forward()?1:0)-(input.backward()?1:0);
            double left=(input.left()?1:0)-(input.right()?1:0);
            if(ahead==0&&left==0)ahead=-1;
            double yaw=toRadians(p.getYRot()),v=.76/hypot(ahead,left);
            Vec3 motion=new Vec3((left*cos(yaw)-ahead*sin(yaw))*v,.15,(ahead*cos(yaw)+left*sin(yaw))*v);
            p.connection.send(new ClientboundSetEntityMotionPacket(p.getId(),motion));
            sound(p,"wind",.32f,1.65f,false);
        }
        s.shift=input.shift();
    }
    private static void injuries(Seat s,long now){
        var f=s.f;
        if(s.priorHp>f.hp){
            sound(s.p,"hurt",.79f,.89f,false);
            s.p.connection.send(new ClientboundHurtAnimationPacket(s.p.getId(),0));
            s.hint("−"+(s.priorHp-f.hp));
            if(!f.alive()){
                s.anchorX=f.x;s.anchorZ=f.z;
                for(Seat ally:roster.values())if(ally!=s)ally.stage.beacon(s.slot,s.p.position(),true);
                title(s.p,"fallen",raid.sand>0?"동료가 가까이 서면 구조됩니다":"남은 불씨가 없습니다");
            }
        }else if(s.priorHp==0&&f.alive()){
            for(Seat ally:roster.values())ally.stage.beacon(s.slot,null,false);
            sound(s.p,"choir",.9f,.84f,false);s.stage.boon(s.p.position(),now,true);
            s.hint("구조 완료");
        }
        s.priorHp=f.hp;
    }
    private static void outcome(long now){
        boolean win=raid.result==Result.VICTORY;
        finish=now+(win?Move.DEATH.length:106);
        if(win&&serial!=raid.serial)cue(now);
        music(win?"dawn":"descent");
        if(win)stage.burst(EclipseStage.O.add(raid.rootX,3.7,raid.rootZ),now+44);
        else {
            int yaw=(int)round(raid.flight.yaw(raid.move,raid.age)/Flight.ANGLE)&127;
            stage.cue(Move.BROKEN,Flight.plan(raid.rootX,raid.rootZ,yaw,yaw,0,raid.move==Move.PURSUIT&&raid.flight.runningStart()),act>=2,now,List.of(),raid.move.ordinal(),raid.flight.cutFrame(raid.move,raid.age));
            for(var s:roster.values())s.stage.shell(stage,raid,s.f);
        }
        boss.setVisible(false);
        Qfx.LOG.info("VESPER ended {} size={} survivors={} ticks={} hp={} utc={}",raid.result,raid.size,raid.live(),raid.tick,raid.hp,System.currentTimeMillis());
        for(Seat s:roster.values()){
            Fighter f=s.f;
            s.show("생존 "+raid.live()+"/"+raid.size+"  ·  피해 "+f.damage+"  ·  구조 "+f.revives,win?GOLD:BONE);
            if(win){
                if(f.damage>0||f.healing>0||f.revives>0||f.contribution>0||f.prevented>0){
                    var book=Pilgrim.of(s.p);
                    if(raid.open)book.openClears++;
                    else book.record(raid.tick);
                }
            }else{
                String why=switch(raid.result){
                    case SILENCE -> raid.move==Move.SEALS?"두 곳 이상의 종이 침묵했습니다":"절명종을 막지 못했습니다";
                    case RAGE -> "검은 해가 전장을 삼켰습니다";
                    default -> "마지막 불꽃까지 꺼졌습니다";
                };
                title(s.p,"ashes",why);
            }
            if(Qfx.QA)Qfx.LOG.info("VESPER score {} damage={} hp={} evades={} aid={} heals={} drinks={} guards={}",
                s.name(),f.damage,f.hp,f.evades,f.revives,f.healing,f.drinks,f.guarded);
        }
    }
    static void tick(MinecraftServer server,long now){
        if(OPEN)muster(server,now);
        deliver(server,now);
        if(raid==null)return;
        for(var seat:new ArrayList<>(roster.values())){
            var p=seat.p;
            boolean connected=server.getPlayerList().getPlayer(p.getUUID())==p;
            if(!connected||(seat.stage!=null&&!field(p))||!p.isAlive())leave(p,connected);
        }
        if(raid==null)return;
        if(waiting!=null){admit(server,now);return;}
        stage.step(now);
        for(Seat s:roster.values())s.animateTitle();
        if(finish!=0){
            for(Seat s:roster.values()){
                s.stage.step(now);
                // The encounter clock is stopped. Keep the belt opaque throughout the outro.
                if(now<finish&&now%20==s.slot%20)s.p.sendOverlayMessage(s.lastHud);
            }
            if(now==finish-96&&raid.result==Result.VICTORY){
                for(Seat s:roster.values())title(s.p,"dawn",duration(raid.tick)+"  ·  "+(raid.open?"공개 원정 토벌":"정식 원정 토벌"));
            }
            if(now>=finish){
                var results=List.copyOf(roster.values());
                boolean report=raid.open;
                int ticks=raid.tick;
                int rescued=0,heals=0,blocked=0;
                for(var s:results){rescued+=s.f.revives;heals+=s.f.healing;blocked+=s.f.prevented;}
                clear();
                for(var s:results){
                    Fighter f=s.f;
                    say(s.p,"피해 "+f.damage+"   회피 "+f.evades+"   치유 "+f.healing+"   아군 보호 "+f.prevented+"   구조 "+f.revives);
                    if(report){
                        say(s.p,"원정대  ·  "+duration(ticks)+"   치유 "+heals+"   보호 "+blocked+"   구조 "+rescued);
                        s.p.sendSystemMessage(action("다시 참가 · "+s.role.label,"open "+s.role.name().toLowerCase(Locale.ROOT))
                            .append("  ").append(action("역할 변경","menu")).append("  ").append(action("전적","record")));
                    }
                }
            }
            return;
        }
        if(!raid.fighting()){outcome(now);return;}
        for(Seat s:roster.values())poll(s);
        // When an input changed the move before this tick, give the new cue its entire wind-up.
        if(serial==raid.serial)raid.advance();
        if(!raid.fighting()){outcome(now);return;}
        if(raid.serial!=serial)cue(now);
        else if(raid.tick%4==0)bar();
        if(Qfx.QA&&raid.tick%4==0)Diagnostics.IO.execute(new Trace(raid.tick,raid.move,raid.age,raid.hp,raid.shields,raid.live(),raid.lit(),System.currentTimeMillis(),raid.bossX,raid.bossY,raid.bossZ,raid.rootX,raid.rootZ,raid.target(),raid.zoneX,raid.zoneZ));
        if(raid.move==Move.SEALS)for(int i=0;i<raid.posts;i++)stage.seal(i,raid.charge[i]>=40,onset);
        boolean impact=raid.lastThunder==raid.tick;
        if(impact){
            Vec3 point=switch(raid.move){
                case SWEEP,RETURN,CORE,LANCE,STAR,WHEEL,GAP -> EclipseStage.O.add(raid.tipX,max(.12,raid.tipY-.36),raid.tipZ);
                default -> EclipseStage.O.add(raid.rootX,.34,raid.rootZ);
            };
            stage.burst(point,now);
        }
        for(Seat s:roster.values()){
            s.stage.shell(stage,raid,s.f);
            injuries(s,now);s.stage.step(now);
            s.kit.refresh(raid.tick%10==s.slot%10,raid.tick%40==s.slot);
            if(raid.lastSeal==raid.tick)sound(s.p,"choir",.73f,1.13f,false);
            if(impact)sound(s.p,"thunder",.86f,1+(float)raid.phase*.047f,false);
            if((raid.tick&3)==(s.slot&3))hud(s);
        }
        if(now-musicTime>=MUSIC_TICKS[raid.phase])music("act"+raid.phase);
    }
    private static long musicTime;
    // Only the loopback load fixture reads this clock. Disk stalls must not hold a server tick.
    private record Trace(int tick,Move move,int age,int hp,int shield,int alive,int lit,long stamp,double x,double y,double z,double rx,double rz,int target,double zx,double zz) implements Runnable {
        public void run(){Qfx.LOG.info("VESPER step {} {} {} {} {} {} {} {} {} {} {} {} {} {} {} {}",tick,move,age,hp,shield,alive,lit,stamp,x,y,z,rx,rz,target,zx,zz);}
    }
    private static final class Diagnostics {
        static final java.util.concurrent.ThreadPoolExecutor IO=new java.util.concurrent.ThreadPoolExecutor(
            0,1,5,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(8),
            Thread.ofPlatform().daemon().name("QFX QA log").factory(),new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());
    }
    static void leave(ServerPlayer p,boolean connected){
        requests.remove(p);
        var ticket=pool.get(p.getUUID());
        if(ticket!=null&&ticket.p==p&&pool.remove(p.getUUID(),ticket)&&connected)p.sendOverlayMessage(Component.empty());
        var s=get(p);
        if(s==null)return;
        boolean first=leader()==s;
        roster.remove(p.getUUID());
        if(raid!=null){
            if(s.f!=null){
                s.f.gone=true;
                if(s.f.hp==0)for(var other:roster.values())if(other.stage!=null)other.stage.beacon(s.slot,null,false);
            }
            if(stage!=null)stage.view.unwatch(p,connected);
            boss.removePlayer(p);
            if(s.kit!=null)s.kit.restore(connected);
            for(var a:roster.values())if(a.kit!=null)a.kit.track(p,false);
            if(connected&&veil!=null)p.connection.send(ClientboundSetPlayerTeamPacket.createRemovePacket(veil));
            if(connected){
                stop(p);
                if(s.stage!=null)s.stage.close();
                p.sendOverlayMessage(Component.empty());
                p.connection.send(new ClientboundClearTitlesPacket(true));
                Pilgrim.of(p).restore(p);
            }
            if(roster.isEmpty()){raid=null;waiting=null;stage=null;voidArena=null;boss=null;bed=null;veil=null;finish=0;}
        }else if(first&&!roster.isEmpty())party("새 파티장  ·  "+leader().name());
    }
    static void shutdown(){requests.clear();pool.reset();clear();}
    static void clear(){
        for(var s:new ArrayList<>(roster.values()))leave(s.p,true);
    }
}
