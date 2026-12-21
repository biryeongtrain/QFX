package qfx;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static qfx.TerrainMaterials.*;

final class MaterialsTest {
    private static Material cube(String texture){
        return new Material(Collections.nCopies(6,new Face(texture,0,false)),0,false,0,1);
    }
    @Test void faceRotationAndLinearIndexFit24Bits(){
        var faces=new ArrayList<Face>();
        for(int i=0;i<6;i++)faces.add(new Face("tex"+i,i%4,i%2==1));
        var m=new Material(faces,63,true,15,1);
        var p=new Palette();
        assertEquals(1,p.intern(m,37));assertEquals(1,p.intern(m,37));
        assertEquals(6,p.high);
        for(int i=0;i<6;i++){
            int bits=(p.words[4+i/2]>>(12*(i%2)))&4095;
            assertEquals(i,bits&127);assertEquals(i%4,(bits>>7)&3);
            assertEquals(i%2,(bits>>9)&1);
        }
        assertEquals(63|(15<<6)|1024|(37<<12),p.words[7]);
        for(int word:p.words)assertEquals(0,word>>>24);
    }
    @Test void neverRecycleVisibleSpritesAndRestoreAfterRemoval(){
        var p=new Palette();
        for(int i=0;i<TILES;i++){
            int code=p.intern(cube("mat"+i),12);
            p.users[code]++;
        }
        assertEquals(204,p.intern(cube("overflow"),12));
        assertEquals("mat0",p.textures[0]);
        p.release(new int[]{1});
        int index=p.intern(cube("new"),12);
        assertTrue(index>0&&index<192);
        assertEquals("new",p.textures[0]);
        for(int i=1;i<TILES;i++)assertEquals("mat"+i,p.textures[i]);
    }
    @Test void sparseConnectedPanes(){
        assertEquals(9,arms(Map.of("north","true","east","true","south","false")));
        assertEquals(6,arms(Map.of("south","true","west","true")));
    }
    @Test void loadRealBlockModels() throws Exception{
        try(var in=getClass().getResourceAsStream("/qfx-engine.zip")){load(in.readAllBytes());}
        assertTrue(rules.size()>=650);
        assertEquals("oak_planks",rules.get("bookshelf").getFirst().choices().getFirst().faces().get(3).texture());
        assertEquals(3,rules.get("red_stained_glass_pane").getFirst().choices().getFirst().geometry());
        for(String key:List.of("glass","blue_stained_glass","ice","tinted_glass","honey_block","slime_block"))
            assertTrue(rules.get(key).getFirst().choices().getFirst().merge(),key);
    }
    @Test void fullCastAdmission(){
        var actors=new ArrayList<Plan02.Actor>();
        for(int i=0;i<24;i++)actors.add(new Plan02.Actor(i,3,true,false,2));
        for(var tier:List.of(BudgetModel.Tier.HIGH,BudgetModel.Tier.SHOW)){
            var frame=Plan02.plan(actors,3,tier,true,false,true,false);
            assertEquals(16,frame.hero().size()+frame.medium().size());
            assertEquals(8,frame.simple().size());
            var stressed=Plan02.plan(actors,3,tier,true,true,true,false);
            assertEquals(3,stressed.hero().size()+stressed.medium().size());
        }
    }
}
