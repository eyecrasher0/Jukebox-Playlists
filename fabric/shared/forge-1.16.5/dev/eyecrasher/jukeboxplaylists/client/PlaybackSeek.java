package dev.eyecrasher.jukeboxplaylists.client;

import dev.eyecrasher.jukeboxplaylists.PlaybackMarkers;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletionException;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.audio.IAudioStream;

/** Carries the server's seek mark through one synchronous level event. */
public final class PlaybackSeek {
    private static final PlaybackMarkers MARKERS = new PlaybackMarkers();

    private PlaybackSeek() {}

    public static boolean begin(Object renderer, Object pos, int event, int data) {
        return MARKERS.begin(renderer, pos, event, data);
    }

    public static boolean seeking() {
        return MARKERS.seeking();
    }

    public static void capturePitch(float pitch) {
        MARKERS.capturePitch(pitch);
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

    public static IAudioStream seek(IAudioStream stream, int ticks) {
        return skipFrames(stream, ticks, 1.0f);
    }

    public static IAudioStream seekAtPitch(IAudioStream stream, int ticks, float pitch) {
        return pitch == 1.0f ? seek(stream, ticks) : skipFrames(stream, ticks, pitch);
    }

    private static IAudioStream skipFrames(IAudioStream stream, int ticks, float pitch) {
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
                    return new IAudioStream() {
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
