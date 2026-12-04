package dev.eyecrasher.jukeboxplaylists;

import java.lang.ref.WeakReference;

/** Tracks one ordered pair of offset and record events on the client thread. */
public final class PlaybackMarkers {
    private static final int ENCODED_START = Integer.MIN_VALUE;
    private WeakReference<Object> source;
    private Object position;
    private int saved;
    private int active;

    public static int encode(int tick) {
        return ENCODED_START + tick;
    }

    public boolean begin(Object source, Object pos, int event, int data) {
        active = 0;
        boolean play = event == PlaybackAudience.PLAY_EVENT || event == 1005;
        boolean encoded = play && data <= ENCODED_START + PlaybackAudience.MAX_SEEK_TICKS;
        if (event == PlaybackAudience.SEEK_EVENT || encoded) {
            this.source = new WeakReference<>(source);
            position = pos;
            int offset = encoded ? data - ENCODED_START : data;
            saved = Math.max(0, Math.min(offset, PlaybackAudience.MAX_SEEK_TICKS));
            return true;
        }
        if (play && this.source != null && this.source.get() == source && pos.equals(position)) active = saved;
        this.source = null;
        position = null;
        saved = 0;
        return false;
    }

    public boolean seeking() {
        return active > 0;
    }

    public int consume() {
        int ticks = active;
        end();
        return ticks;
    }

    public void end() {
        active = 0;
    }
}
