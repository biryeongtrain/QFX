package qfx;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import static java.lang.Math.*;
import static qfx.Requiem.*;

/** GUI units. The vanilla client renders the raid's bitmap font at its native HUD anchors.
 *  All dynamic values remain server authoritative. No entity, texture upload or pack swap per update. */
final class VesperUi {
    private static final FontDescription FONT=new FontDescription.Resource(Identifier.parse("qfx:vesper"));
    private static final int PAPER=0xffefd4, GOLD=0xffcf84, ADVICE=0x99f4d6, ICE=0xa5ddff, FIRE=0xff8562, WHITE=0xffffff;
    private record Run(String text,int width){}
    private final Map<String,Run> glyphs;
    VesperUi(byte[] data) throws IOException {
        var map=new HashMap<String,Run>();
        var file=JsonParser.parseString(new String(data,StandardCharsets.UTF_8)).getAsJsonObject();
        for(var row:file.entrySet()){
            var value=row.getValue().getAsJsonObject();
            map.put(row.getKey(),new Run(value.get("text").getAsString(),value.get("width").getAsInt()));
        }
        for(String key:List.of("crown","panel","belt/blade","belt/guard","belt/cantor","summary","parapet","caption","arrival","seal","four","rise",
                "knell","fallen","dawn","ashes","readout/?","hint/?","hp/?","sp/?","cool/?","uses/?","subtitle/?","telegraph/?","value/?"))
            if(!map.containsKey(key))throw new IOException("Missing UI art "+key);
        for(String row:List.of("0","1","2","3","blade","guard","cantor")){
            var strip=map.get("roles/"+row);
            if(strip==null||strip.width!=198)throw new IOException("Bad role menu strip "+row);
        }
        glyphs=Map.copyOf(map);
    }
    private static MutableComponent render(String text,int color){
        return Component.literal(text).withStyle(s->s.withFont(FONT).withColor(color).withoutShadow());
    }
    private static void shift(StringBuilder out,int pixels){
        while(pixels!=0){
            int n=clamp(pixels,-30,30);
            out.append((char)(0xe040+n));
            pixels-=n;
        }
    }
    // The title anchor is 8 pixels from the left of the 176px vanilla chest.
    // Draw four consecutive 198x55 strips without changing the global inventory UI.
    MutableComponent roles(Role selected){
        var buf=new StringBuilder();
        for(int row=0;row<4;row++){
            String key=row==3&&selected!=null?selected.name().toLowerCase(Locale.ROOT):Integer.toString(row);
            Run strip=glyphs.get("roles/"+key);
            shift(buf,row==0?-19:-strip.width);
            buf.append(strip.text);
        }
        return render(buf.toString(),WHITE);
    }
    private Run letters(String style,String text,int limit){
        var buf=new StringBuilder();
        int width=0;
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(c==' '){
                if(width+3>limit)break;
                shift(buf,3);
                width+=3;
            }else{
                Run r=glyphs.get(style+"/"+c);
                if(r==null)r=glyphs.get(style+"/?");
                if(width+r.width>limit)break;
                buf.append(r.text);
                width+=r.width;
            }
        }
        return new Run(buf.toString(),width);
    }
    /** Group adjacent glyphs with the same tint into one component. Keep the final
     *  advance fixed so that changing numbers never shifts a frame or pointer. */
    private static final int[] STEPS={24,16,8,4,2,1};
    private final class Canvas {
        final MutableComponent result=Component.empty();
        final StringBuilder buffer=new StringBuilder();
        final int width;
        int x,tint=WHITE;
        Canvas(String plate){
            var art=glyphs.get(plate);
            width=art.width;
            add(0,art,WHITE);
        }
        void flush(){
            if(!buffer.isEmpty()){
                result.append(render(buffer.toString(),tint));
                buffer.setLength(0);
            }
        }
        void add(int at,Run r,int color){
            if(tint!=color){flush();tint=color;}
            shift(buffer,at-x);
            buffer.append(r.text);
            x=at+r.width;
        }
        void center(int mid,int max,String style,String text,int color){
            var r=letters(style,text,max);
            add(mid-r.width/2,r,color);
        }
        void fill(int start,int length,String key){
            for(int step:STEPS){
                while(length>=step){
                    add(start,glyphs.get(key+step),WHITE);
                    length-=step;
                    start+=step;
                }
            }
        }
        MutableComponent finish(){
            shift(buffer,width-x);flush();
            return result;
        }
    }
    MutableComponent title(String key){
        return render(glyphs.get(key).text,WHITE);
    }
    MutableComponent subtitle(String text,String scene,int frame){
        Canvas c=new Canvas("caption");
        c.center(76,148,"subtitle",text,PAPER);
        // This layer is anchored to the lower rule on the 4x plate. Updating only the
        // 2x subtitle leaves the client's title fade time and the reticle undisturbed.
        if(frame>=0&&frame<36){
            double t=frame/36.0;
            int distance=(int)round(4+55*(1-pow(1-t,1.85)));
            int intensity=clamp((int)round(8*sin(PI*pow(t,.72))),1,6);
            Run flare=glyphs.get("spark"+intensity);
            int color=scene.equals("ashes")?0xff8260:0xffe799;
            c.add(76-distance-24,flare,color);
            c.add(76+distance-24,flare,color);
        }
        return c.finish();
    }
    MutableComponent button(String text){
        var button=glyphs.get("button/"+text);
        return button==null?Component.literal("["+text+"]").withColor(GOLD):render(button.text,WHITE);
    }
    MutableComponent chat(String text,int color){
        // Use a separate Unicode font for chat so links, usernames, copying and line breaks work normally.
        return Component.literal(text).withStyle(s->s.withFont(CHAT).withColor(color).withoutShadow());
    }
    private static final FontDescription RELIC=new FontDescription.Resource(Identifier.parse("qfx:relic"));
    MutableComponent relic(Role role){
        String name=switch(role){case BLADE->"서약의 장검";case GUARD->"종루의 철퇴";case CANTOR->"새벽의 음차";};
        return Component.literal("◇  "+name+"  ◇").withStyle(s->s.withFont(RELIC).withColor(WHITE).withItalic(false).withoutShadow());
    }
    private static final FontDescription CHAT=new FontDescription.Resource(Identifier.parse("qfx:letter"));
    MutableComponent muster(Role role,int size,int guards,int cantors,String when){
        var c=new Canvas("panel");
        c.center(47,63,"readout",role.label+"  "+size+"/30",GOLD);
        c.center(131,112,"readout","칼날 "+(size-guards-cantors)+"  수문 "+guards+"  성가 "+cantors,PAPER);
        c.center(216,64,"readout",when,ADVICE);
        return c.finish();
    }
    MutableComponent boss(Requiem r){
        var c=new Canvas("crown");
        var m=r.move;
        int remain=max(0,m.nextHit(r.age)-r.age);
        boolean barrier=m==Move.KNELL;
        int value=barrier?r.shields:r.hp, limit=barrier?r.breakMax:r.maxHp;
        c.fill(32,clamp(ceilDiv(value*200,limit),0,200),barrier?"blue":"red");
        String roman=barrier||r.phase==3?"III":r.phase==2?"II":"I";
        c.center(40,43,"value",roman+"   "+ceilDiv(r.hp*100,r.maxHp)+"%",GOLD);
        c.center(224,43,"value",r.live()+"/"+r.size+"인",r.live()<r.size?ICE:ADVICE);
        String text=m.label, timer="";
        int tint=PAPER;
        switch(m){
            case INTRO -> {text="첫 번째 서약";tint=GOLD;}
            case DEATH -> {text="마지막 여운";tint=GOLD;}
            case SEALS -> {
                StringBuilder bells=new StringBuilder();
                for(int i=0;i<r.posts;i++)bells.append(BELLS[i]).append(r.charge[i]>=40?"◆":Integer.toString(min(r.standing[i],9))).append("  ");
                text=bells.toString().stripTrailing();
                timer=ceilDiv(remain,20)+"초";
                tint=ICE;
            }
            case KNELL -> {text="방벽 "+r.shields+"   집중 공격";timer=ceilDiv(remain,20)+"초";tint=ICE;}
            case BROKEN -> {timer=ceilDiv(m.length-r.age,20)+"초";tint=ADVICE;}
            default -> {
                if(m==Move.RETURN)text=r.age<=28?"삼연참  I  ·  앞":r.age<=46?"삼연참  II  ·  뒤":"삼연참  III  ·  앞";
                if(remain>0)timer=(remain/20)+"."+((remain%20)/2)+"초";
            }
        }
        var words=letters("telegraph",text,timer.isEmpty()?141:114);
        var count=letters("telegraph",timer,26);
        int gap=timer.isEmpty()?0:7;
        int left=132-(words.width+count.width+gap)/2;
        c.add(left,words,tint);
        if(!timer.isEmpty())c.add(left+words.width+gap,count,remain<=12&&m!=Move.BROKEN?FIRE:GOLD);
        return c.finish();
    }
    /** The visible state only. Avoid reconstructing unchanged overlays on every HUD poll. */
    record Belt(Role role,int hp,int energy,int flasks,int embers,int combo,
                String attack,String roll,String skill,String flask,int cd,int sip,int skillArc,int flaskArc,
                String hint,int tint,boolean wide,int cover){
        // Match Hud.extractPlayerHealth's stack height, including armor above hearts.
        static int cover(float hp,float absorption,int armor){
            int rows=(int)ceil((ceil(hp)+ceil(absorption))/20.0);
            int top=(armor>0?49:41)+(rows-1)*max(12-rows,3);
            return top<=60?0:1+clamp(ceilDiv(top-79,24),0,10);
        }
        static Belt project(Requiem raid,Fighter f,String hint,int tint,int cover){
            int now=raid.tick;
            boolean disabled=!raid.fighting()||!f.alive();
            boolean canHit=!disabled&&raid.vulnerable();
            boolean canCast=!disabled&&raid.move!=Move.INTRO&&(f.role!=Role.BLADE||raid.vulnerable());
            int skill=disabled?0:ceilDiv(max(0,f.skillReady-now),20);
            int sip=disabled?0:ceilDiv(max(0,f.sipReady-now),20);
            return new Belt(f.role,f.hp,f.stamina,f.flasks,raid.sand,
                canHit&&now-f.lastHit<=27?f.combo:0,
                state(canHit&&f.swingReady<=now&&f.stamina>=9,canHit&&now-f.lastHit<7),
                state(!disabled&&f.rollReady<=now&&f.stamina>=30,!disabled&&f.dodgeUntil>now),
                state(canCast&&skill==0&&f.stamina>=18,!disabled&&f.wardUntil>now),
                state(!disabled&&sip==0&&f.flasks>0&&f.hp<f.role.life,false),
                skill,sip,arc(f.skillReady-now,f.role.skillTicks),arc(f.sipReady-now,SIP_TICKS),hint,tint,disabled,cover);
        }
        private static int arc(int ticks,int duration){
            return clamp(ceilDiv(ticks*12,duration),1,12);
        }
        private static String state(boolean available,boolean lit){
            return lit?"lit":available?"ready":"spent";
        }
    }
    MutableComponent fighter(Belt b){
        String role=b.role.name().toLowerCase(Locale.ROOT);
        var c=new Canvas("belt/"+role);
        c.fill(32,clamp(ceilDiv(b.hp*72,b.role.life),0,72),"life");
        c.fill(32,clamp(ceilDiv(b.energy*72,100),0,72),"energy");
        for(int i=0;i<b.combo;i++)c.add(36+i*22,glyphs.get("chain"),WHITE);
        c.add(155,glyphs.get("attack/"+b.attack),WHITE);
        c.add(176,glyphs.get("roll/"+b.roll),WHITE);
        c.add(197,glyphs.get(role+"/"+b.skill),WHITE);
        c.add(218,glyphs.get("flask/"+b.flask),WHITE);
        if(b.cover>0){
            c.add(36,glyphs.get("parapet"),WHITE);
            for(int i=1;i<b.cover;i++)c.add(37,glyphs.get("extension"+i),WHITE);
        }
        if(b.cd>0)c.add(199,glyphs.get("clock"+b.skillArc),WHITE);
        if(b.sip>0)c.add(220,glyphs.get("clock"+b.flaskArc),WHITE);
        if(b.wide)c.add(38,glyphs.get("summary"),WHITE);
        else c.center(219,15,"hint",Integer.toString(b.embers),GOLD);
        c.center(132,b.wide?174:80,"hint",b.hint,b.tint);
        c.center(79,48,"hp",b.hp+" / "+b.role.life,b.hp*3<=b.role.life?FIRE:PAPER);
        c.center(79,48,"sp",b.energy+" / 100",b.energy<30?GOLD:ADVICE);
        if(b.cd>0)c.center(207,15,"cool",Integer.toString(b.cd),PAPER);
        if(b.sip>0)c.center(228,15,"cool",Integer.toString(b.sip),PAPER);
        c.center(234,8,"uses",Integer.toString(b.flasks),b.flasks==0?FIRE:ICE);
        return c.finish();
    }
}
