package dev.eyecrasher.jukeboxplaylists.client;

import dev.eyecrasher.jukeboxplaylists.PlaybackMarkers;
import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.Arrays;
import javax.sound.sampled.AudioFormat;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.SoundSystemException;
import paulscode.sound.codecs.CodecJOrbis;

/** The legacy sound engine passes the resource URL to a separate decoder thread. */
public final class LegacyStreamCodec extends CodecJOrbis {
    public static final PlaybackMarkers MARKERS = new PlaybackMarkers();
    private static final String OFFSET = "jukebox-playlists=";
    private static boolean installed;
    private long bytesToSkip;

    public static void capturePitch(float pitch) {
        MARKERS.capturePitch(pitch);
    }

    public static URL withOffset(URL resource) {
        double pitch = MARKERS.pitch();
        int ticks = MARKERS.consume();
        if (ticks == 0 || resource == null) return resource;
        try {
            if (!installed) {
                SoundSystemConfig.setCodec("ogg", LegacyStreamCodec.class);
                installed = true;
            }
            return new URL(resource.getProtocol(), resource.getHost(), resource.getPort(),
                    resource.getFile() + "#" + OFFSET + (ticks * pitch), new URLStreamHandler() {
                        @Override protected URLConnection openConnection(URL ignored) throws IOException {
                            return resource.openConnection();
                        }
                    });
        } catch (IOException | SoundSystemException failure) {
            return resource;
        }
    }

    @Override public boolean initialize(URL resource) {
        bytesToSkip = 0;
        if (!super.initialize(resource)) return false;
        String marker = resource.getRef();
        if (marker != null && marker.startsWith(OFFSET)) {
            double ticks = Double.parseDouble(marker.substring(OFFSET.length()));
            computeOffset(ticks);
        }
        return true;
    }

    private void computeOffset(double ticks) {
        AudioFormat format = getAudioFormat();
        if (format.getFrameSize() > 0 && format.getFrameRate() > 0) {
            bytesToSkip = (long) (format.getFrameRate() * ticks / 20) * format.getFrameSize();
        }
    }

    @Override public SoundBuffer read() {
        SoundBuffer sound;
        while ((sound = super.read()) != null && bytesToSkip > 0) {
            int bytes = sound.audioData.length;
            if (bytes > bytesToSkip) return trim(sound);
            bytesToSkip -= bytes;
            if (bytes == 0) return null;
        }
        return sound;
    }

    @Override public SoundBuffer readAll() {
        SoundBuffer sound = super.readAll();
        return sound == null || bytesToSkip == 0 ? sound : trim(sound);
    }

    private SoundBuffer trim(SoundBuffer sound) {
        int offset = (int) Math.min(bytesToSkip, sound.audioData.length);
        bytesToSkip = 0;
        return new SoundBuffer(Arrays.copyOfRange(sound.audioData, offset, sound.audioData.length), sound.audioFormat);
    }
}
