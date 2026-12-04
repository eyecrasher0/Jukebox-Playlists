package dev.eyecrasher.jukeboxplaylists;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Tracks listeners independently of the lifetime of a client's copy of the chunk. */
public final class PlaybackAudience<P> {
    public static final int SEEK_EVENT = 0x4A501010;
    public static final int URL_SEEK_EVENT = 0x4A501011;
    public static final int PLAY_EVENT = 1010;
    public static final int MAX_SEEK_TICKS = 20 * 60 * 60;
    public static final double HEARING_DISTANCE_SQUARED = 64 * 64;

    private Set<P> listeners = newListeners();
    private Set<P> nearby = newListeners();
    private Object record;
    private long elapsed = -1;

    private static <P> Set<P> newListeners() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    public void update(Object current, long tick, boolean restored, Iterable<P> players,
            Predicate<P> inRange, BiConsumer<P, Integer> start, Consumer<P> stop) {
        boolean changed = record != current || tick < elapsed;
        for (P player : players) {
            boolean heard = listeners.contains(player);
            if (current == null || !inRange.test(player)) {
                if (heard) stop.accept(player);
                continue;
            }
            nearby.add(player);
            // Vanilla already broadcasts the first note when a disc is inserted.
            if ((changed || !heard) && (restored || tick > 2)) {
                start.accept(player, (int) Math.min(Math.max(tick, 0), MAX_SEEK_TICKS));
            }
        }
        Set<P> previous = listeners;
        listeners = nearby;
        nearby = previous;
        nearby.clear();
        record = current;
        elapsed = tick;
    }
}
