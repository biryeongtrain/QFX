package qfx;

import java.util.List;
import java.util.UUID;
import java.util.Objects;

/** Server-thread contract. Implementations hold no gameplay authority. */
public interface VisualApi {
    record Key(UUID instance, long generation, String dimension) {
        public Key {
            Objects.requireNonNull(instance);
            if(dimension==null||dimension.isBlank())throw new IllegalArgumentException("dimension");
        }
    }
    record Point(double x,double y,double z) {
        public Point {
            if (!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z))
                throw new IllegalArgumentException("point");
        }
    }
    enum Role { SOURCE, TARGET, ALLY, OBSERVER }
    enum End { COMPLETE, CANCELLED, REPLACED, EXPIRED, UNLOADED, DISCONNECTED }
    record Viewer(UUID id, long connectionEpoch, Role role) {
        public Viewer { Objects.requireNonNull(id); Objects.requireNonNull(role); }
    }
    record Cue(long eventId, String recipe, long startTick, int duration,
               Point origin, Point end, Point normal, int seed, List<Viewer> viewers) {
        public Cue {
            if (duration<=0 || eventId<0 || startTick<0) throw new IllegalArgumentException("time or event ID");
            Objects.requireNonNull(recipe); Objects.requireNonNull(origin);
            Objects.requireNonNull(end); Objects.requireNonNull(normal);
            viewers = List.copyOf(viewers);
        }
    }
    interface Handle extends AutoCloseable {
        boolean active();
        /** Idempotent. Does not complete gameplay objectives or award rewards. */
        void stop(End cause);
        default void close() { stop(End.CANCELLED); }
    }
    interface Scene extends Handle {
        Key key();
        /** Deduplicated by eventId for this open scene's lifetime. */
        Handle emit(Cue cue);
        /** Ignore stale connection epochs. */
        void detach(UUID viewer, long connectionEpoch);
    }
    Scene open(Key key);
}
