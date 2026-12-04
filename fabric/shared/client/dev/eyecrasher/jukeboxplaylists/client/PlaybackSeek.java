package dev.eyecrasher.jukeboxplaylists.client;

import dev.eyecrasher.jukeboxplaylists.PlaybackAudience;
import dev.eyecrasher.jukeboxplaylists.PlaybackMarkers;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionException;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.core.BlockPos;

/** Carries the server's seek mark through one synchronous level event. */
public final class PlaybackSeek {
    private static final PlaybackMarkers MARKERS = new PlaybackMarkers();
    private static final Map<BlockPos, UrlSeek> URL_SEEKS = new LinkedHashMap<>();
    private static WeakReference<Object> connection = new WeakReference<>(null);

    private PlaybackSeek() {}

    public static boolean begin(Object handler, BlockPos pos, int event, int data) {
        if (handler != connection.get()) {
            URL_SEEKS.clear();
            connection = new WeakReference<>(handler);
        }
        if (event == PlaybackAudience.URL_SEEK_EVENT) {
            if (data <= 0) {
                URL_SEEKS.remove(pos);
                return true;
            }
            long now = System.nanoTime();
            URL_SEEKS.values().removeIf(seek -> seek.expires < now);
            if (URL_SEEKS.size() >= 64) URL_SEEKS.remove(URL_SEEKS.keySet().iterator().next());
            URL_SEEKS.put(pos, new UrlSeek(Math.min(data, PlaybackAudience.MAX_SEEK_TICKS),
                    now + 120_000_000_000L));
            return true;
        }
        return MARKERS.begin(handler, pos, event, data);
    }

    public static int urlOffset(int x, int y, int z) {
        UrlSeek seek = URL_SEEKS.remove(new BlockPos(x, y, z));
        return seek == null || seek.expires < System.nanoTime() ? 0 : seek.ticks;
    }

    private static final class UrlSeek {
        final int ticks;
        final long expires;

        UrlSeek(int ticks, long expires) {
            this.ticks = ticks;
            this.expires = expires;
        }
    }

    public static boolean seeking() {
        return MARKERS.seeking();
    }

    public static int consume() {
        return MARKERS.consume();
    }

    public static void end() {
        MARKERS.end();
    }

    public static AudioStream seek(AudioStream stream, int ticks) {
        AudioFormat format = stream.getFormat();
        int frameSize = format.getFrameSize();
        double frameRate = format.getFrameRate();
        if (frameSize <= 0 || frameRate <= 0) return stream;
        long remaining = (long) (frameRate * ticks / 20) * frameSize;
        int block = Math.max(1, 65536 / frameSize) * frameSize;
        try {
            while (remaining > 0) {
                ByteBuffer pcm = stream.read((int) Math.min(block, remaining));
                int size = pcm.remaining();
                if (size == 0) break;
                if (size > remaining) {
                    pcm.position(pcm.position() + (int) remaining);
                    ByteBuffer tail = pcm.slice();
                    return new AudioStream() {
                        @Override public AudioFormat getFormat() { return format; }
                        @Override public ByteBuffer read(int bytes) throws IOException {
                            if (!tail.hasRemaining()) return stream.read(bytes);
                            ByteBuffer packet = tail.slice();
                            int size = Math.min(bytes, tail.remaining());
                            packet.limit(size);
                            tail.position(tail.position() + size);
                            return packet;
                        }
                        @Override public void close() throws IOException { stream.close(); }
                    };
                }
                remaining -= size;
            }
            return stream;
        } catch (IOException failure) {
            try {
                stream.close();
            } catch (IOException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw new CompletionException(failure);
        }
    }
}
