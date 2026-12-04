package dev.eyecrasher.jukeboxplaylists;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Tracks listeners independently of the lifetime of a client's copy of the chunk. */
public final class PlaybackAudience<P> {
    public static final int SEEK_EVENT = 0x4A501010;
    public static final int URL_SEEK_EVENT = 0x4A501011;
    public static final int PLAY_EVENT = 1010;
    public static final int MUSIC_BOX_SEEK_EVENT = 0x4A501012;
    public static final double HEARING_DISTANCE_SQUARED = 64 * 64;

    private Set<P> listeners = newListeners();
    private Set<P> nearby = newListeners();
    private Object record;
    private long elapsed = -1;
    private long lastGameTick = Long.MIN_VALUE;

    private static <P> Set<P> newListeners() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    public static <P> Set<P> recipients(Iterable<P> players, Predicate<P> receivesCue) {
        Set<P> recipients = newListeners();
        for (P player : players) {
            if (receivesCue.test(player)) recipients.add(player);
        }
        return recipients;
    }

    public boolean tracks(Object current) {
        return current != null && record == current;
    }

    public boolean release(Object current) {
        if (!tracks(current)) return false;
        listeners.clear();
        return true;
    }

    public void update(Object current, long tick, Predicate<P> initialCue, Supplier<? extends Iterable<P>> players,
            Predicate<P> inRange, BiConsumer<P, Integer> start, Consumer<P> stop) {
        update(current, tick, initialCue, players, inRange, start, stop, false);
    }

    public void update(long gameTick, Object current, long tick, Predicate<P> initialCue,
            Supplier<? extends Iterable<P>> players, Predicate<P> inRange, BiConsumer<P, Integer> start, Consumer<P> stop) {
        boolean missedTick = lastGameTick != Long.MIN_VALUE && gameTick - lastGameTick > 1;
        lastGameTick = gameTick;
        update(current, tick, initialCue, players, inRange, start, stop, missedTick);
    }

    private void update(Object current, long tick, Predicate<P> initialCue, Supplier<? extends Iterable<P>> players,
            Predicate<P> inRange, BiConsumer<P, Integer> start, Consumer<P> stop, boolean missedTick) {
        if (current == null) {
            listeners.forEach(stop);
            listeners.clear();
            record = null;
            elapsed = -1;
            return;
        }
        boolean changed = record != current || tick < elapsed || initialCue != null || missedTick;
        int offset = (int) Math.min(Math.max(tick, 0), Integer.MAX_VALUE);
        for (P player : players.get()) {
            boolean cued = initialCue != null && initialCue.test(player);
            boolean heard = listeners.contains(player);
            if (!inRange.test(player)) {
                if (heard || cued) stop.accept(player);
                continue;
            }
            nearby.add(player);
            if (!cued && (changed || !heard)) start.accept(player, offset);
        }
        Set<P> previous = listeners;
        listeners = nearby;
        nearby = previous;
        nearby.clear();
        record = current;
        elapsed = tick;
    }
}
