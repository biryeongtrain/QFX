package qfx;

import java.util.*;
import qfx.VisualApi.*;

/** Server-thread scene scheduler. Projection callbacks see only currently leased viewers. */
public final class Director implements Tracks.Engine {
    public interface Output {
        boolean valid(Key key,Viewer viewer);
        void start(Key key,Viewer viewer,long id, Object content,long start,int remaining);
        void end(Key key,Viewer viewer,long id,End cause);
    }
    private final Map<Key,Stage> active=new LinkedHashMap<>();
    private final Output out;
    private final Runnable check;
    public Director(Output out){this(out,()->{});}
    Director(Output out,Runnable check){
        this.out=Objects.requireNonNull(out);
        this.check=Objects.requireNonNull(check);
    }
    public Tracks open(Key key){check.run();return active.computeIfAbsent(Objects.requireNonNull(key),Stage::new);}
    public void tick(long tick){
        check.run();
        for(Stage s:active.values()){
            var it=s.items.values().iterator();
            while(it.hasNext()){
                Entry e=it.next();
                if(!e.live){it.remove();continue;}
                long age=tick-e.scope.start();
                if(age<0)continue;
                if(age>=e.scope.duration()){e.stop(End.EXPIRED);it.remove();continue;}
                for(var v:e.scope.audience()){
                    if(e.detached.contains(v))continue;
                    if(!out.valid(s.key,v)){e.detach(v,End.DISCONNECTED);continue;}
                    if(e.sent.add(v))out.start(s.key,v,e.scope.id(),e.payload,e.scope.start(),e.scope.duration()-(int)age);
                }
            }
        }
    }
    public void detach(UUID player,long epoch){for(Stage s:active.values())s.detach(player,epoch);}
    public void close(){for(Stage s:List.copyOf(active.values()))s.close();}
    public int sceneCount(){return active.size();}
    private final class Stage implements Tracks {
        final Key key;
        final Map<Long,Entry> items=new LinkedHashMap<>();
        final Set<Long> seen=new HashSet<>();
        boolean live=true;
        Stage(Key k){key=k;}
        public Key key(){return key;}
        public boolean active(){return live;}
        private Handle submit(Scope scope,Object data){
            check.run();
            if(!live)throw new IllegalStateException("closed");
            Entry e=items.get(scope.id());
            if(e!=null)return e;
            if(!seen.add(scope.id()))return new Handle(){public boolean active(){return false;}public void stop(End reason){}};
            e=new Entry(key,scope,data);items.put(scope.id(),e);return e;
        }
        public Handle emit(Cue c){return submit(new Scope(c.eventId(),c.startTick(),c.duration(),c.viewers()),c);}
        public Handle play(Scope scope,Track track){
            if(track instanceof MovingPoint && scope.duration()>255)
                throw new IllegalArgumentException("moving light duration must be 1..255 ticks");
            if(track instanceof Motion m&&m.action().actor().generation()!=key.generation())
                throw new IllegalArgumentException("stale actor generation");
            if(track instanceof Wave&&scope.duration()!=Wave.TICKS)
                throw new IllegalArgumentException("wave duration");
            return submit(scope,Objects.requireNonNull(track));
        }
        public void detach(UUID id,long epoch){
            check.run();
            for(var e:items.values())for(var v:e.scope.audience())
                if(v.id().equals(id)&&v.connectionEpoch()==epoch)e.detach(v,End.DISCONNECTED);
        }
        public void revoke(long generation){if(key.generation()==generation)stop(End.REPLACED);}
        public void stop(End cause){
            if(!live)return;
            check.run();
            live=false;active.remove(key,this);
            items.values().forEach(e->e.stop(cause));items.clear();seen.clear();
        }
    }
    private final class Entry implements Handle {
        final Key key;
        final Tracks.Scope scope;
        final Object payload;
        boolean live=true;
        final Set<Viewer> sent=new HashSet<>(),detached=new HashSet<>();
        Entry(Key k,Tracks.Scope s,Object data){key=k;scope=s;payload=data;}
        void detach(Viewer v,End reason){
            detached.add(v);
            if(sent.remove(v))out.end(key,v,scope.id(),reason);
        }
        public void stop(End reason){
            if(!live)return;
            check.run();
            live=false;
            for(var v:sent)out.end(key,v,scope.id(),reason);
            sent.clear();
        }
        public boolean active(){return live;}
    }
}
