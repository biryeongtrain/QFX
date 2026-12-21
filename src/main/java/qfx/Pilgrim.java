package qfx;

import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

/** Stored in the same vanilla player save as the dimension and game mode, including on disconnect. */
public interface Pilgrim {
    Ledger qfx$vesper();
    static Ledger of(ServerPlayer p){return ((Pilgrim)p).qfx$vesper();}

    record Home(String level,double x,double y,double z,float yaw,float pitch,int mode){
        static Home at(ServerPlayer p){
            return new Home(p.level().dimension().identifier().toString(),p.getX(),p.getY(),p.getZ(),p.getYRot(),p.getXRot(),p.gameMode().getId());
        }
        void write(ValueOutput o){
            o.putString("level",level);o.putDouble("x",x);o.putDouble("y",y);o.putDouble("z",z);
            o.putFloat("yaw",yaw);o.putFloat("pitch",pitch);o.putInt("mode",mode);
        }
        static Home read(ValueInput i){
            return new Home(i.getStringOr("level","minecraft:overworld"),i.getDoubleOr("x",0),i.getDoubleOr("y",64),
                i.getDoubleOr("z",0),i.getFloatOr("yaw",0),i.getFloatOr("pitch",0),i.getIntOr("mode",0));
        }
    }
    final class Ledger {
        Home home;
        int clears,best,openClears;
        boolean muted;
        public void load(ValueInput data){
            data.child("qfx_vesper").ifPresent(i->{
                clears=i.getIntOr("clears",0);best=i.getIntOr("best",0);
                muted=i.getBooleanOr("muted",false);openClears=i.getIntOr("open_clears",0);
                home=i.child("home").map(Home::read).orElse(null);
            });
        }
        public void save(ValueOutput data){
            if(clears==0&&home==null&&!muted&&openClears==0)return;
            ValueOutput o=data.child("qfx_vesper");
            o.putInt("clears",clears);o.putInt("best",best);
            o.putBoolean("muted",muted);o.putInt("open_clears",openClears);
            if(home!=null)home.write(o.child("home"));
        }
        void record(int ticks){
            clears++;if(best==0||ticks<best)best=ticks;
        }
        void restore(ServerPlayer p){
            if(home==null)return;
            var server=p.level().getServer();
            p.setGameMode(GameType.byId(home.mode));
            if(p.level().dimension().equals(EclipseStage.KEY)){
                var dest=server.getLevel(ResourceKey.create(Registries.DIMENSION,Identifier.parse(home.level)));
                p.setDeltaMovement(Vec3.ZERO);p.resetFallDistance();
                boolean ok;
                if(dest!=null&&!dest.dimension().equals(EclipseStage.KEY))
                    ok=p.teleportTo(dest,home.x,home.y,home.z,Set.of(),home.yaw,home.pitch,false);
                else {
                    dest=server.overworld();
                    var pos=p.adjustSpawnLocation(dest,dest.getRespawnData().pos());
                    ok=p.teleportTo(dest,pos.getX()+.5,pos.getY(),pos.getZ()+.5,Set.of(),0,0,false);
                }
                if(!ok)return;
            }
            home=null;
        }
    }
}
