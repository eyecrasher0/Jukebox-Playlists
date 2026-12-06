package dev.eyecrasher.jukeboxplaylists;

import java.io.Closeable;
import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Carries a decoded stream through SoundEngine's synchronous channel submission. */
public final class PendingStream {
    private static final Logger LOGGER = Logger.getLogger("jukebox-playlists");
    private static final ThreadLocal<PendingStream> SUBMITTING = new ThreadLocal<>();
    private Closeable stream;
    private boolean cancelled;
    private BooleanSupplier claim;
    private boolean queued;

    public void submit(Closeable decoded, BooleanSupplier claim, Runnable operation) {
        synchronized (this) {
            if (!cancelled) {
                stream = decoded;
                decoded = null;
            }
        }
        close(decoded);
        this.claim = claim;
        PendingStream previous = SUBMITTING.get();
        SUBMITTING.set(this);
        try {
            operation.run();
        } finally {
            if (previous == null) SUBMITTING.remove();
            else SUBMITTING.set(previous);
            if (!queued) {
                claim.getAsBoolean();
                cancel();
            }
        }
    }

    public static Runnable guard(Runnable operation, BooleanSupplier channelOpen, Runnable retire) {
        PendingStream pending = SUBMITTING.get();
        if (pending == null) return operation;
        pending.queued = true;
        return () -> {
            boolean current = pending.claim.getAsBoolean();
            if (current && channelOpen.getAsBoolean() && pending.transfer()) {
                operation.run();
            } else {
                retire.run();
                pending.cancel();
            }
        };
    }

    public void cancel() {
        Closeable abandoned;
        synchronized (this) {
            cancelled = true;
            abandoned = stream;
            stream = null;
        }
        close(abandoned);
    }

    private synchronized boolean transfer() {
        if (cancelled) return false;
        stream = null;
        return true;
    }

    public interface Source {
        void playlist$retire();
    }

    private static void close(Closeable stream) {
        if (stream == null) return;
        try {
            stream.close();
        } catch (IOException failure) {
            LOGGER.log(Level.WARNING, "Could not close a canceled record stream", failure);
        }
    }
}
