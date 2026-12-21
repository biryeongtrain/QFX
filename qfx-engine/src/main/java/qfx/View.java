package qfx;

import java.util.*;
import net.minecraft.network.protocol.common.ClientboundPostEffectsPacket;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;
import qfx.engine.mixin.ItemAccess;

/** Entities exist only on this connection. The real Entity constructor allocates a unique ID.
 * A command delta updates the single stack. Unchanged poses emit no packets. */
final class View implements AutoCloseable {
    final ServerPlayer p;
    private final Map<String,Node> nodes=new HashMap<>();
    private Identifier chain;
    long packets;
    private static final class Node {
        final Display.ItemDisplay e;
        String asset;
        List<Integer> colors=List.of();
        Node(ServerPlayer p,Vec3 origin){
            e=new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY,p.level());
            e.setPos(origin);
        }
    }
    View(ServerPlayer viewer){p=viewer;}
    private void send(Packet<?> packet){
        kim.biryeong.minigamelib.cinematic.CameraViews.send(p,packet);
        packets++;
    }
    // ItemStack data components are shallow-copied. Netty can still be encoding this list
    // when ShadowField reuses its scratch array for the next tick.
    static CustomModelData snapshot(List<Integer> colors){
        return new CustomModelData(List.of(),List.of(),List.of(),List.copyOf(colors));
    }
    void put(String key,String asset,Vec3 at,int color){put(key,asset,at,List.of(color));}
    void put(String key,String asset,Vec3 at,List<Integer> colors){
        Node n=nodes.get(key);
        if(n!=null && !n.e.position().equals(at)){drop(key);n=null;}
        if(n==null){
            n=new Node(p,at);
            nodes.put(key,n);
            var e=n.e;
            send(new ClientboundAddEntityPacket(e.getId(),e.getUUID(),at.x,at.y,at.z,0,0,EntityTypes.ITEM_DISPLAY,0,Vec3.ZERO,0));
        }
        if(asset.equals(n.asset) && colors.equals(n.colors))return;
        var i=new ItemStack(Items.PAPER);
        i.set(DataComponents.ITEM_MODEL,Identifier.parse("qfx:"+asset));
        var payload=snapshot(colors);
        i.set(DataComponents.CUSTOM_MODEL_DATA,payload);
        ((ItemAccess)n.e).qfx$stack(i);
        var dirty=n.e.getEntityData().packDirty();
        if(dirty!=null){
            send(new ClientboundSetEntityDataPacket(n.e.getId(),dirty));
        }
        n.colors=payload.colors();n.asset=asset;
    }
    void shadows(Vec3 at,List<ShadowSet.Pose> poses,int composition){
        put("lens","lens",at,ShadowSet.encode(at,poses,Qfx.packs.rigs,composition));
    }
    void releaseShadows(){
        drop("lens");
        grade(null);
    }
    void drop(String key){
        Node n=nodes.remove(key);
        if(n!=null){send(new ClientboundRemoveEntitiesPacket(n.e.getId()));}
    }
    int count(){return nodes.size();}
    void prime(String first,String... extra){
        // Send a pair together so a slow resource reload cannot skip a short
        // high-quality stage in between two consecutive client packet polls.
        var ids=new ArrayList<>(p.getPostEffects());
        chain=Identifier.parse("qfx:"+first);
        ids.add(chain);for(String id:extra)ids.add(Identifier.parse("qfx:"+id));
        kim.biryeong.minigamelib.cinematic.CameraViews.send(p,new ClientboundPostEffectsPacket(ids));
        packets++;
    }
    void grade(String effect){
        Identifier id=effect==null?null:Identifier.parse("qfx:"+effect);
        if(Objects.equals(chain,id))return;
        var ids=new ArrayList<>(p.getPostEffects());
        if(id!=null)ids.add(id);
        kim.biryeong.minigamelib.cinematic.CameraViews.send(p,new ClientboundPostEffectsPacket(ids));
        chain=id;packets++;
    }
    void clearNodes(){
        if(!nodes.isEmpty()){
            send(new ClientboundRemoveEntitiesPacket(nodes.values().stream().mapToInt(n->n.e.getId()).toArray()));
            nodes.clear();
        }
    }
    public void close(){
        clearNodes();grade(null);
    }
}
