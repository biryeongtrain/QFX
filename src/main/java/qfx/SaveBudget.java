package qfx;

import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import qfx.mixin.*;

/** Optional pre-save on the original server thread. The regular pass is the deadline.
 * Only the timed autosave may reuse a player write. Manual saves and shutdown always save all. */
public final class SaveBudget {
    private static final Set<ServerPlayer> ready=Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean enabled=Boolean.getBoolean("qfx.spreadSaves");
    private static MinecraftServer auto;
    private static long first,playerNanos,total,max;
    private static int count;
    static void init(){enabled=Boolean.getBoolean("qfx.spreadSaves");reset();}
    private static void reset(){ready.clear();auto=null;total=max=count=0;}
    static int test(MinecraftServer s,boolean on){
        if(!Qfx.QA||!ready.isEmpty()||auto!=null)return 0;
        enabled=on;
        ((SaveAccess)s).qfx$remaining(65);
        Qfx.LOG.info("QA countdown 65, spread={}",on);
        return 1;
    }
    static void step(MinecraftServer s){
        if(!enabled)return;
        int left=((SaveAccess)s).qfx$remaining();
        PlayerList list=s.getPlayerList();
        int window=Math.min(60,(list.getPlayers().size()+1)/2);
        if(left<1||left>window||!s.isAutoSave()){
            if(!ready.isEmpty())reset();
            return;
        }
        int n=0;
        for(ServerPlayer p:list.getPlayers()){
            if(ready.contains(p))continue;
            long start=System.nanoTime();
            ((PlayerSave)list).qfx$write(p);
            long dt=System.nanoTime()-start;
            ready.add(p);total+=dt;max=Math.max(max,dt);count++;
            if(++n>=2||dt>=5_000_000)break;
        }
    }
    public static void begin(MinecraftServer server){
        auto=server;first=System.nanoTime();playerNanos=0;
    }
    public static boolean players(PlayerList list){
        if(auto==null||auto.getPlayerList()!=list||!enabled||ready.isEmpty())return false;
        for(ServerPlayer p:list.getPlayers())if(!ready.contains(p))((PlayerSave)list).qfx$write(p);
        written();return true;
    }
    public static void written(){if(auto!=null&&playerNanos==0)playerNanos=System.nanoTime()-first;}
    public static void finish(MinecraftServer s){
        long duration=System.nanoTime()-first;
        if(Qfx.QA)Qfx.LOG.info("AUTOSAVE utc={} tick={} players={} spread={} early={} totalNs={} playerNs={} earlyNs={} maxSingleNs={}",
            System.currentTimeMillis(),s.overworld().getGameTime(),s.getPlayerList().getPlayers().size(),
            enabled,count,duration,playerNanos,total,max);
        reset();
    }
}
