package dev.eyecrasher.jukeboxplaylists.client;

import dev.eyecrasher.jukeboxplaylists.PlaybackAudience;
import dev.eyecrasher.jukeboxplaylists.PlaybackMarkers;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.core.BlockPos;

/** Carries the server's seek mark through one synchronous level event. */
public final class PlaybackSeek {
    private static final PlaybackMarkers MARKERS = new PlaybackMarkers();
    private static final Map<BlockPos, UrlSeek> URL_SEEKS = new LinkedHashMap<>();
    private static final ThreadLocal<UrlSeek> URL_START = new ThreadLocal<>();
    private static WeakReference<Object> urlLevel = new WeakReference<>(null);

    private PlaybackSeek() {}

    private static void updateUrlLevel(Object level) {
        if (level == null || level != urlLevel.get()) {
            URL_SEEKS.clear();
            urlLevel = new WeakReference<>(level);
        }
    }

    public static synchronized boolean begin(Object level, BlockPos pos, int event, int data) {
        updateUrlLevel(level);
        if (event == PlaybackAudience.URL_SEEK_EVENT || event == PlaybackAudience.MUSIC_BOX_SEEK_EVENT) {
            URL_SEEKS.remove(pos);
            if (data >= 0 && level != null) {
                long now = System.nanoTime();
                URL_SEEKS.values().removeIf(seek -> !seek.accepted && now - seek.expires >= 0);
                if (URL_SEEKS.size() >= 64) {
                    Iterator<UrlSeek> marks = URL_SEEKS.values().iterator();
                    while (marks.hasNext()) {
                        if (!marks.next().accepted) {
                            marks.remove();
                            break;
                        }
                    }
                }
                URL_SEEKS.put(pos, new UrlSeek(pos, event, data, now + 120_000_000_000L));
            }
            return true;
        }
        if (event == PlaybackAudience.PLAY_EVENT || event == 1011) URL_SEEKS.remove(pos);
        return MARKERS.begin(level, pos, event, data);
    }

    public static synchronized void beginUrl(BlockPos pos, int event, boolean play) {
        URL_START.remove();
        Object level = Minecraft.getInstance().level;
        updateUrlLevel(level);
        if (pos == null || level == null) return;
        if (!play) {
            URL_SEEKS.remove(pos);
            return;
        }
        long now = System.nanoTime();
        UrlSeek seek = URL_SEEKS.get(pos);
        if (seek == null || seek.event != event || seek.accepted || now - seek.expires >= 0) {
            if (event != PlaybackAudience.URL_SEEK_EVENT) {
                URL_SEEKS.remove(pos);
                return;
            }
            // VinURL's original server cue precedes any playlist seek marker.
            seek = new UrlSeek(pos, event, 0, now + 120_000_000_000L);
            URL_SEEKS.put(pos, seek);
        }
        seek.accepted = true;
        URL_START.set(seek);
    }

    public static void endUrl() {
        URL_START.remove();
    }

    public static <T> Consumer<T> carryUrl(Consumer<T> callback) {
        return carryUrl(callback, false);
    }

    public static <T> Consumer<T> carryUrlCompletion(Consumer<T> callback) {
        return carryUrl(callback, true);
    }

    private static <T> Consumer<T> carryUrl(Consumer<T> callback, boolean completeDownload) {
        UrlSeek seek = currentUrl();
        if (seek == null) return callback;
        return value -> Minecraft.getInstance().execute(
                () -> runWithUrl(seek, () -> callback.accept(value), completeDownload));
    }

    public static Runnable carryUrl(Runnable callback) {
        UrlSeek seek = currentUrl();
        return seek == null ? callback : () -> Minecraft.getInstance().execute(() -> runWithUrl(seek, callback, false));
    }

    private static void runWithUrl(UrlSeek seek, Runnable callback, boolean completeDownload) {
        if (!completeDownload && !isCurrentUrl(seek)) return;
        UrlSeek previous = currentUrl();
        URL_START.set(seek);
        try {
            callback.run();
        } finally {
            if (previous == null) endUrl();
            else URL_START.set(previous);
        }
    }

    public static UrlSeek currentUrl() {
        return URL_START.get();
    }

    public static synchronized boolean isCurrentUrl(UrlSeek seek) {
        updateUrlLevel(Minecraft.getInstance().level);
        return URL_SEEKS.get(seek.position) == seek;
    }

    public static int urlOffset(UrlSeek seek) {
        return isCurrentUrl(seek) ? seek.ticks : 0;
    }

    public static synchronized boolean finishUrl(UrlSeek seek) {
        updateUrlLevel(Minecraft.getInstance().level);
        return URL_SEEKS.remove(seek.position, seek);
    }

    public interface UrlSound {
        UrlSeek playlist$urlSeek();
    }

    public static final class UrlSeek {
        private final BlockPos position;
        private final int event;
        private final int ticks;
        private final long expires;
        private boolean accepted;
        private float pitch = 1.0f;

        private UrlSeek(BlockPos position, int event, int ticks, long expires) {
            this.position = position;
            this.event = event;
            this.ticks = ticks;
            this.expires = expires;
        }

        public float pitch() { return pitch; }
    }

    public static boolean seeking() {
        return MARKERS.seeking();
    }

    public static void capturePitch(SoundInstance sound, float pitch) {
        MARKERS.capturePitch(pitch);
        if (sound instanceof UrlSound) {
            UrlSeek seek = ((UrlSound) sound).playlist$urlSeek();
            if (seek != null) seek.pitch = pitch;
        }
    }

    public static float pitch() {
        return MARKERS.pitch();
    }

    public static int consume() {
        return MARKERS.consume();
    }

    public static void end() {
        MARKERS.end();
    }

    public static AudioStream seekAtPitch(AudioStream stream, int ticks, float pitch) {
        return skipFrames(stream, ticks, pitch);
    }

    private static AudioStream skipFrames(AudioStream stream, int ticks, float pitch) {
        AudioFormat format = stream.getFormat();
        int frameSize = format.getFrameSize();
        double frameRate = format.getFrameRate();
        if (frameSize <= 0 || frameRate <= 0) return stream;
        long remaining = (long) (frameRate * ticks * pitch / 20) * frameSize;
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
