package qfx;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static qfx.VisualApi.*;
import static qfx.Tracks.*;

class EngineTest implements Director.Output {
    List<String> record=new ArrayList<>();
    Director engine=new Director(this);
    Viewer player=new Viewer(UUID.randomUUID(),4,Role.TARGET);
    Key key=new Key(UUID.randomUUID(),33,"test:scene");
    Tracks stage=engine.open(key);
    Scope scope=new Scope(1,120,4,List.of(player,new Viewer(player.id(),3,Role.TARGET)));
    Track anim=new Motion(new Action(new Actor(42,33,"warden","bronze"),"port:slash","blade_tip",140));
    boolean valid=true;
    public boolean valid(Key k,Viewer v){return valid && v.connectionEpoch()==4;}
    public void start(Key k,Viewer v,long id,Object content,long at,int left){record.add("start "+left);}
    public void end(Key k,Viewer v,long id,End cause){record.add("end "+cause);}
    @Test void lifecycle(){
        Handle a=stage.play(scope,anim);
        assertSame(a,stage.play(scope,anim));engine.tick(119);assertTrue(record.isEmpty());
        engine.tick(121);engine.tick(122);engine.tick(124);engine.tick(125);
        assertEquals(List.of("start 3","end EXPIRED"),record);
        assertFalse(stage.play(scope,anim).active());
        assertFalse(a.active());
        stage.close();stage.close();assertEquals(0,engine.sceneCount());
        assertThrows(IllegalStateException.class,()->stage.play(scope,anim));
    }
    @Test void revoke(){stage.play(scope,anim);engine.tick(120);stage.revoke(34);assertTrue(stage.active());stage.revoke(33);assertFalse(stage.active());engine.tick(122);assertEquals(List.of("start 4","end REPLACED"),record);}
    @Test void detach(){stage.play(scope,anim);engine.tick(120);engine.detach(player.id(),3);assertEquals(1,record.size());engine.detach(player.id(),4);engine.tick(121);assertEquals(List.of("start 4","end DISCONNECTED"),record);}
    @Test void revokedBeforeStart(){stage.play(scope,anim);valid=false;engine.tick(120);valid=true;engine.tick(121);assertTrue(record.isEmpty());}
    @Test void noReplayExpired(){stage.play(scope,anim);engine.tick(135);assertTrue(record.isEmpty());}
    @Test void policy(){Check02.main(new String[0]);}
    @Test void signals(){DesignTest.main(new String[0]);}
}
