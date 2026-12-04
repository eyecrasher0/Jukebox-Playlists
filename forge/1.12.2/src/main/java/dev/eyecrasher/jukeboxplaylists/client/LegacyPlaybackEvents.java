package dev.eyecrasher.jukeboxplaylists.client;

import net.minecraft.util.math.BlockPos;

public final class LegacyPlaybackEvents {
    private LegacyPlaybackEvents() {}

    public static void begin(Object renderer, int event, BlockPos pos, int data) {
        LegacyStreamCodec.MARKERS.begin(renderer, pos, event, data);
    }

    public static void end() {
        LegacyStreamCodec.MARKERS.end();
    }
}
