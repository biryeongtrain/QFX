package qfx;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipFile;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.Requiem.*;

/** Check packet content against the resource pack that will actually be deployed. */
class VesperUiTest {
    static VesperUi ui;
    static JsonObject runs;
    static final Map<Character,Integer> advances=new HashMap<>();
    @BeforeAll static void load() throws Exception {
        try(var zip=new ZipFile("build/qfx.zip")){
            var data=zip.getInputStream(zip.getEntry("qfx-ui.json")).readAllBytes();
            ui=new VesperUi(data);
            runs=JsonParser.parseString(new String(data,StandardCharsets.UTF_8)).getAsJsonObject();
            for(var row:runs.entrySet()){
                var run=row.getValue().getAsJsonObject();
                var text=run.get("text").getAsString();
                int width=run.get("width").getAsInt()*2/text.length();
                for(int i=0;i<text.length();i+=2)assertNull(advances.put(text.charAt(i),width+1));
            }
            for(int d=-30;d<=30;d++)advances.put((char)(0xe040+d),d);
        }
    }
    private static String check(Component component,int width){
        var text=component.getString();
        assertEquals(width,text.chars().map(c->advances.get((char)c)).sum());
        for(var style:List.of("hp","sp","cool","uses","hint","subtitle","readout","value","telegraph"))
            assertFalse(text.contains(glyph(style+"/?")),style);
        return text;
    }
    private static String glyph(String key){
        return runs.getAsJsonObject(key).get("text").getAsString();
    }
    @Test void allRoleStripsShareTheSameHitGrid(){
        var text=check(ui.roles(null),198-19);
        for(int n=0;n<4;n++)assertTrue(text.contains(glyph("roles/"+n)));
        for(var role:Role.values()){
            var active=check(ui.roles(role),198-19);
            assertTrue(active.contains(glyph("roles/"+role.name().toLowerCase(Locale.ROOT))));
            assertFalse(active.contains(glyph("roles/3")));
        }
        assertEquals(81,RoleMenu.SLOTS);
        var hit=net.minecraft.world.inventory.ContainerInput.PICKUP;
        for(int slot=0;slot<81;slot++){
            assertEquals(Role.values()[(slot%9)/3],RoleMenu.target(slot,0,hit));
            assertNull(RoleMenu.target(slot,1,hit));
            for(var mode:net.minecraft.world.inventory.ContainerInput.values())
                if(mode!=hit)assertNull(RoleMenu.target(slot,0,mode));
        }
        for(int slot:new int[]{-999,-1,81,999})assertNull(RoleMenu.target(slot,0,hit));
    }
    @Test void allPhasesHaveFixedWidthIncludingShieldAndLowHealth(){
        var r=new Requiem(Collections.nCopies(30,Role.GUARD),true,9L);
        for(var m:Move.values()){
            r.move=m;
            r.shields=r.breakMax;
            for(var t:List.of(0,1,m.length/2,m.length-1)){
                r.age=t;
                var bar=check(ui.boss(r),264);
                assertTrue(bar.contains(glyph("value/인")));
                if(m==Move.KNELL)assertTrue(bar.contains(glyph("blue24")));
            }
        }
        r.hp=1;r.move=Move.GAP;
        assertTrue(check(ui.boss(r),264).contains(glyph("red1")));
    }
    @Test void titleAndSubtitleNeverShiftDuringAnimation(){
        for(var key:List.of("arrival","four","seal","rise","knell","fallen","ashes","dawn")){
            check(ui.title(key),96);
            for(int i=0;i<=36;i++){
                String text=check(ui.subtitle("공개 원정 · 30인 · 수문 · 북쪽 종",key,i),152);
                assertTrue(text.contains(glyph("subtitle/종")));
                assertEquals(i<36,java.util.stream.IntStream.rangeClosed(1,6).anyMatch(n->text.contains(glyph("spark"+n))));
            }
        }
    }
    @Test void partyAndFighterReadoutsPreserveLastSymbol(){
        for(var role:Role.values()){
            var r=new Requiem(Collections.nCopies(30,role),true,43);
            var f=r.members.getFirst();r.move=Move.SWEEP;
            for(int hp:new int[]{1,20,role.life}){
                f.hp=hp;
                var text=check(ui.fighter(VesperUi.Belt.project(r,f,"북↘ 32m 100%",0xffffff,0)),264);
                assertTrue(text.contains(glyph("hint/%")));
                assertTrue(text.contains(glyph("uses/3")));
            }
            var text=check(ui.muster(role,30,10,10,"다음 원정 대기"),264);
            assertTrue(text.contains(glyph("readout/기")));
        }
    }
    @Test void beltUsesCooldownBoundariesAndRecovery(){
        var r=new Requiem(List.of(Role.GUARD,Role.CANTOR),true,9L);
        Fighter f=r.members.getFirst();
        assertTrue(check(ui.fighter(VesperUi.Belt.project(r,f,"북쪽 종 담당",0xffffff,0)),264).contains(glyph("attack/spent")));
        r.move=Move.SWEEP;
        f.hp=35;f.stamina=88;f.combo=3;f.lastHit=0;f.swingReady=12;f.skillReady=204;f.sipReady=66;
        for(int tick=0;tick<=205;tick++){
            r.tick=tick;
            var b=VesperUi.Belt.project(r,f,"표적 ↗ 14m",0xffffff,0);
            String row=check(ui.fighter(b),264);
            assertTrue(row.contains(glyph("guard/"+(tick<204?"spent":"ready"))));
            assertTrue(row.contains(glyph("flask/"+(tick<66?"spent":"ready"))));
            assertEquals(tick<=27,row.contains(glyph("chain")));
            assertEquals((Math.max(0,204-tick)+19)/20,b.cd());
            if(tick<204)assertTrue(row.contains(glyph("clock"+Math.ceilDiv((204-tick)*12,204))));
            if(tick<66)assertTrue(row.contains(glyph("clock"+Math.ceilDiv((66-tick)*12,66))));
        }
        f.hp=0;
        String row=check(ui.fighter(VesperUi.Belt.project(r,f,"구조 대기",0xffffff,0)),264);
        assertTrue(row.contains(glyph("summary")));
        assertFalse(row.contains(glyph("life1")));
        assertTrue(row.contains(glyph("guard/spent")));
        f.hp=1;
        assertTrue(check(ui.fighter(VesperUi.Belt.project(r,f,"구조 완료",0xffffff,0)),264).contains(glyph("life1")));
    }
    @Test void largeHealthBarsAndThreeDigitReadouts(){
        var r=new Requiem(List.of(Role.GUARD,Role.CANTOR),true,42L);
        assertEquals(0,VesperUi.Belt.cover(20,20,20));
        assertEquals(1,VesperUi.Belt.cover(20,24,20));
        for(int i=0;i<=11;i++){
            var b=VesperUi.Belt.project(r,r.members.getFirst(),"북쪽 종 담당",0xffffff,i);
            String row=check(ui.fighter(b),264);
            assertTrue(row.contains(glyph("hp/1")+glyph("hp/5")+glyph("hp/5")));
            assertEquals(2,row.split(java.util.regex.Pattern.quote(glyph("hp/1")+glyph("hp/5")+glyph("hp/5")),-1).length-1);
            assertEquals(4,row.split(java.util.regex.Pattern.quote(glyph("sp/0")),-1).length-1);
            assertEquals(i>0,row.contains(glyph("parapet")));
        }
    }
    @Test void normalChatStaysCopyableAndMissingManifestFailsEarly(){
        String message="공개 원정  ·  Alice_71  /vesper open guard";
        assertEquals(message,ui.chat(message,0xffffff).getString());
        assertThrows(IOException.class,()->new VesperUi("{}".getBytes(StandardCharsets.UTF_8)));
    }
}
