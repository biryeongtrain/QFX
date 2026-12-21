package qfx;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Shared CPU work across coincident cameras. Each projection owns only its sent pages. */
final class LiveSurface {
    private final Map<TerrainField.Key,TerrainField> fields=new LinkedHashMap<>();
    private int cursor;
    static final int SIDE=24;
    void changed(ServerLevel level,BlockPos at){
        if(fields.isEmpty()||!level.getServer().isSameThread())return;
        for(var f:fields.values())if(f.key.level()==level)f.invalidate(at);
    }
    void tick(long now,boolean pressure){
        if(!pressure&&!fields.isEmpty()){
            // Fixed global budget, shared by co-located viewers. Patrol repairs missed edits.
            var list=fields.values().toArray(TerrainField[]::new);
            long begin=System.nanoTime();
            int missed=0;
            for(int i=0;i<5&&missed<list.length;){
                var f=list[Math.floorMod(cursor++,list.length)];
                if((i!=0||now%4!=0)&&!f.pending()){missed++;continue;}
                f.step(f.pending());i++;missed=0;
                if(System.nanoTime()-begin>700_000)break;
            }
        }
    }
    void clear(){fields.clear();cursor=0;}
    static List<Integer> encode(int header,int[] mask){
        if(mask.length!=SIDE)throw new IllegalArgumentException();
        var out=new ArrayList<Integer>(SIDE+1);out.add(header);
        for(int m:mask)out.add(m&0xffffff);
        return out;
    }

    final class Projection {
        final View view;
        final TerrainField.Page[] sent=new TerrainField.Page[TerrainField.COUNT];
        final String[] sprites=new String[TerrainMaterials.TILES];
        TerrainField field;
        long serial;
        Projection(View view,TerrainField.Key key){
            this.view=view;
            field=fields.computeIfAbsent(key,TerrainField::new);
            field.references++;
        }
        void dropField(boolean send){
            if(field==null)return;
            if(--field.references==0)fields.remove(field.key,field);
            if(send){
                view.drop("surface");
                for(int i=0;i<sprites.length;i++)if(sprites[i]!=null)view.drop("tile"+i);
                for(int i=0;i<sent.length;i++)if(sent[i]!=null)view.drop("brick"+i);
            }
            field=null;serial=0;Arrays.fill(sent,null);Arrays.fill(sprites,null);
        }
        void sync(){
            if(field==null || serial==field.serial)return;
            Vec3 at=field.key.at();serial=field.serial;
            int updates=0;
            for(int i=0;i<sent.length;i++)if(sent[i]!=field.pages[i]){
                var page=sent[i]=field.pages[i];
                if(page==null)view.drop("brick"+i);
                else view.put("brick"+i,"brick/"+i,at,page.colors());
                updates++;
            }
            for(int i=0;i<sprites.length;i++){
                String texture=field.palette.textures[i];
                if(Objects.equals(sprites[i],texture))continue;
                sprites[i]=texture;
                if(texture==null)view.drop("tile"+i);
                else view.put("tile"+i,"tile/"+texture,at,0xB34D00|i);
                if(Qfx.QA)Qfx.LOG.info("tile slot={} texture={}",i,texture);
            }
            view.put("surface","surface",at,field.header);
            if(Qfx.QA&&updates>0)Qfx.LOG.info("field SYNC pages={} packets={} tick={}",updates,view.packets,field.key.level().getServer().overworld().getGameTime());
        }
    }
}
