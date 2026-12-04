package dev.eyecrasher.jukeboxplaylists.client;

public final class LegacyPlaybackEvents {
    private LegacyPlaybackEvents() {}

    public static void begin(Object renderer, int event, int x, int y, int z, int data) {
        LegacyStreamCodec.MARKERS.begin(renderer, x + "," + y + "," + z, event, data);
    }

    public static void end() {
        LegacyStreamCodec.MARKERS.end();
    }
}
