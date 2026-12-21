package qfx;

import java.util.*;
import java.util.function.Predicate;

/** FIFO for the next public expedition. */
final class Muster<T> {
    private final LinkedHashMap<UUID,Ticket<T>> seats=new LinkedHashMap<>();
    private record Ticket<T>(T value,long at) {}
    private final int minimum;
    static final int LIMIT=30,MAX_WAIT=20*600;

    Muster(int min){minimum=Math.clamp(min,2,LIMIT);}
    int size(){return seats.size();}
    int minimum(){return minimum;}
    boolean empty(){return seats.isEmpty();}
    T get(UUID id){var t=seats.get(id);return t==null?null:t.value;}
    boolean enter(UUID id,T who,long now){
        if(!seats.containsKey(id)&&seats.size()>=LIMIT)return false;
        seats.put(id,new Ticket<>(who,now));return true;
    }
    boolean remove(UUID id,T match){
        var t=seats.get(id);
        if(t==null||t.value!=match)return false;
        seats.remove(id);
        return true;
    }
    void reset(){seats.clear();}
    record State<T>(List<T> members,List<T> expired){}
    /** Take a fresh, non-consuming snapshot. Only a successful /vesper start consumes tickets. */
    State<T> snapshot(long now,Predicate<T> valid){
        List<T> members=new ArrayList<>(),expired=new ArrayList<>();
        for(var it=seats.values().iterator();it.hasNext();){
            var t=it.next();
            if(!valid.test(t.value)||now-t.at>=MAX_WAIT){
                it.remove();expired.add(t.value);
            }else members.add(t.value);
        }
        return new State<>(List.copyOf(members),List.copyOf(expired));
    }
}
