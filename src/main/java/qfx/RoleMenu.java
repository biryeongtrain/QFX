package qfx;

import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** One virtual 9x5 screen. The client also draws four rows of local inventory cells.
 * Back all 81 hit targets with private empty cells, never with real inventory stacks. */
public final class RoleMenu extends AbstractContainerMenu {
    static final int COLUMNS=9, ROWS=5, SLOTS=(ROWS+4)*COLUMNS;
    private final ServerPlayer owner;
    private boolean committed;

    private RoleMenu(int id,ServerPlayer owner){
        super(MenuType.GENERIC_9x5,id);
        this.owner=owner;
        var targets=new SimpleContainer(SLOTS);
        for(int index=0;index<SLOTS;index++){
            int row=index/COLUMNS;
            int y=row<ROWS?18+row*18:row==ROWS+3?180:122+(row-ROWS)*18;
            addSlot(new Slot(targets,index,8+index%COLUMNS*18,y));
        }
    }

    static boolean open(ServerPlayer p,Requiem.Role selected){
        if(p.containerMenu instanceof RoleMenu)return true;
        return p.openMenu(new SimpleMenuProvider((id,inv,owner)->new RoleMenu(id,p),
            QfxDemo.raidAssets.ui().roles(selected))).isPresent();
    }
    static Requiem.Role target(int slot,int button,ContainerInput input){
        if(slot<0||slot>=SLOTS||button!=0||input!=ContainerInput.PICKUP)return null;
        return switch(slot%COLUMNS/3){
            case 0 -> Requiem.Role.BLADE;
            case 1 -> Requiem.Role.GUARD;
            default -> Requiem.Role.CANTOR;
        };
    }

    // Handle the packet before vanilla starts a transaction. Closing in clicked() would
    // apply its predicted slot updates to the next container after the transition.
    public static boolean intercept(ServerPlayer p,ServerboundContainerClickPacket packet){
        if(!(p.containerMenu instanceof RoleMenu menu))return false;
        if(menu.owner!=p||packet.containerId()!=menu.containerId||menu.committed)return true;
        if(!menu.stillValid(p)){
            p.closeContainer();return true;
        }
        var role=target(packet.slotNum(),packet.buttonNum(),packet.containerInput());
        if(role==null||packet.stateId()!=menu.getStateId()||!menu.getCarried().isEmpty()){
            menu.sendAllDataToRemote();return true;
        }
        p.resetLastActionTime();
        menu.committed=true;
        p.closeContainer();
        VesperRaid.choose(p,role);
        return true;
    }

    @Override public boolean stillValid(Player who){
        return who==owner&&!committed&&!who.isSpectator()&&who.isAlive()&&!who.isRemoved()
            &&!VesperRaid.inArena(owner);
    }
    @Override public void clicked(int slot,int button,ContainerInput input,Player who){}
    @Override public ItemStack quickMoveStack(Player who,int index){return ItemStack.EMPTY;}
    @Override public boolean canDragTo(Slot slot){return false;}

    @Override public void removed(Player player){
        super.removed(player);
        // Includes Esc, a change of screen, and automatic travel while changing roles.
        if(player==owner&&!owner.hasDisconnected())owner.inventoryMenu.sendAllDataToRemote();
    }
}
