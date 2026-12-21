package qfx;

import com.mojang.datafixers.util.Pair;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.scores.*;
import net.minecraft.network.syncher.SynchedEntityData;
import qfx.mixin.RaidFlags;
import static net.minecraft.world.entity.EquipmentSlot.*;

/** Equipment and first person weapon are packet-only. No inventory writes. */
final class Vestments {
    private final ServerPlayer wearer;
    private final ClientboundSetEquipmentPacket outfit,empty;
    private final Set<ServerPlayer> hidden=Collections.newSetFromMap(new IdentityHashMap<>());
    private byte flags;
    private final ItemStack weapon;
    private int shown=-1;
    void hand(boolean force){
        var inventory=wearer.getInventory();
        int selected=inventory.getSelectedSlot();
        if(shown==selected&&!force)return;
        if(shown>=0&&shown!=selected)wearer.connection.send(inventory.createInventoryUpdatePacket(shown));
        shown=selected;
        wearer.connection.send(new ClientboundSetPlayerInventoryPacket(shown,weapon.copy()));
        wearer.connection.send(new ClientboundSetPlayerInventoryPacket(net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND,ItemStack.EMPTY));
    }
    private final Set<ServerPlayer> watching=Collections.newSetFromMap(new IdentityHashMap<>());
    private final ItemStack[] observed=new ItemStack[6];
    private static final EquipmentSlot[] SLOTS={HEAD,CHEST,LEGS,FEET,MAINHAND,OFFHAND};
    Vestments(ServerPlayer wearer,Requiem.Role role){
        this.wearer=wearer;
        String key=role.name().toLowerCase(Locale.ROOT);
        var id=Identifier.parse("qfx:vesper_"+key);
        var asset=ResourceKey.create(EquipmentAssets.ROOT_ID,id);
        List<Pair<EquipmentSlot,ItemStack>> kit=new ArrayList<>(6);
        for(var slot:SLOTS){
            ItemStack item;
            if(slot==OFFHAND)item=ItemStack.EMPTY;
            else {
                item=new ItemStack(Items.PAPER);
                if(slot==MAINHAND)item.set(DataComponents.ITEM_MODEL,Identifier.parse("qfx:order/"+key));
                else item.set(DataComponents.EQUIPPABLE,Equippable.builder(slot).setAsset(asset).build());
            }
            kit.add(Pair.of(slot,item));
        }
        weapon=kit.get(4).getSecond().copy();
        weapon.set(DataComponents.ITEM_NAME,QfxDemo.raidAssets.ui().relic(role));
        outfit=new ClientboundSetEquipmentPacket(wearer.getId(),kit);
        List<Pair<EquipmentSlot,ItemStack>> stripped=new ArrayList<>(6);
        for(var slot:SLOTS)stripped.add(Pair.of(slot,ItemStack.EMPTY));
        empty=new ClientboundSetEquipmentPacket(wearer.getId(),stripped);
        flags=wearer.getEntityData().get(RaidFlags.qfx$flags());
        changed();
    }
    void track(ServerPlayer viewer,boolean add){
        if(!add){watching.remove(viewer);hidden.remove(viewer);}
        else if(watching.add(viewer))viewer.connection.send(outfit);
    }
    private boolean changed(){
        boolean dirty=false;
        for(int i=0;i<SLOTS.length;i++){
            var stack=wearer.getItemBySlot(SLOTS[i]);
            if(observed[i]==null||!ItemStack.matches(observed[i],stack)){
                observed[i]=stack.copy();dirty=true;
            }
        }
        return dirty;
    }
    private ClientboundSetEntityDataPacket visibility(boolean hide){
        byte value=hide?(byte)(flags|(1<<RaidFlags.qfx$invisible())):flags;
        return new ClientboundSetEntityDataPacket(wearer.getId(),List.of(SynchedEntityData.DataValue.create(RaidFlags.qfx$flags(),value)));
    }
    void refresh(boolean checkGear,boolean reconcile){
        boolean dirty=checkGear&&changed();
        hand(dirty||reconcile);
        byte prior=flags;
        flags=wearer.getEntityData().get(RaidFlags.qfx$flags());
        for(var viewer:watching){
            double dx=wearer.getX()-viewer.getX(),dz=wearer.getZ()-viewer.getZ();
            double d2=dx*dx+dz*dz;
            boolean was=hidden.contains(viewer);
            boolean hide=d2<(was?6.25:4.)&&Math.abs(wearer.getY()-viewer.getY())<2.25;
            if(hide&&d2>1.35){
                var forward=viewer.getLookAngle();
                double lateral=dx*forward.z-dz*forward.x;
                hide=dx*forward.x+dz*forward.z>0&&Math.abs(lateral)<(was?1.18:.91);
            }
            if(was!=hide){
                if(hide)hidden.add(viewer);else hidden.remove(viewer);
                viewer.connection.send(visibility(hide));
                viewer.connection.send(hide?empty:outfit);
            }else{
                if(hide&&prior!=flags)viewer.connection.send(visibility(true));
                if(dirty)viewer.connection.send(hide?empty:outfit);
            }
        }
    }
    void restore(boolean connected){
        if(connected&&shown>=0){
            var inventory=wearer.getInventory();
            wearer.connection.send(inventory.createInventoryUpdatePacket(shown));
            wearer.connection.send(inventory.createInventoryUpdatePacket(net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND));
            shown=-1;
        }
        List<Pair<EquipmentSlot,ItemStack>> kit=new ArrayList<>(6);
        for(var slot:SLOTS)kit.add(Pair.of(slot,wearer.getItemBySlot(slot).copy()));
        var packet=new ClientboundSetEquipmentPacket(wearer.getId(),kit);
        for(var viewer:watching)viewer.connection.send(packet);
        flags=wearer.getEntityData().get(RaidFlags.qfx$flags());
        for(var viewer:hidden)viewer.connection.send(visibility(false));
        watching.clear();hidden.clear();
    }

    /** A temporary client-side team for unassigned participants only. Leave existing teams intact. */
    static PlayerTeam veil(List<ServerPlayer> members){
        var mock=new Scoreboard();
        var team=mock.addPlayerTeam("qfx"+UUID.randomUUID().toString().substring(0,12));
        team.setNameTagVisibility(Team.Visibility.NEVER);
        team.setSeeFriendlyInvisibles(false);
        team.setCollisionRule(Team.CollisionRule.NEVER);
        for(var p:members)if(p.getTeam()==null)mock.addPlayerToTeam(p.getScoreboardName(),team);
        var packet=ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team,true);
        for(var p:members)p.connection.send(packet);
        return team;
    }
}
