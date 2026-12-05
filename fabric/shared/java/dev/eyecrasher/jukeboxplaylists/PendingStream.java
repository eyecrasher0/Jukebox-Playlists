package dev.eyecrasher.jukeboxplaylists;

import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.CompletionException;
import java.util.function.BooleanSupplier;

/** Carries a decoded stream through SoundEngine's synchronous channel submission. */
public final class PendingStream {
    private static final ThreadLocal<PendingStream> SUBMITTING = new ThreadLocal<>();
    private final Closeable stream;
    private final BooleanSupplier claim;
    private boolean queued;

    private PendingStream(Closeable stream, BooleanSupplier claim) {
        this.stream = stream;
        this.claim = claim;
    }

    public static void submit(Closeable stream, BooleanSupplier claim, Runnable operation) {
        PendingStream pending = new PendingStream(stream, claim);
        SUBMITTING.set(pending);
        try {
            operation.run();
        } finally {
            SUBMITTING.remove();
            if (!pending.queued) {
                claim.getAsBoolean();
                pending.close();
            }
        }
    }

    public static Runnable guard(Runnable operation, BooleanSupplier channelOpen) {
        PendingStream pending = SUBMITTING.get();
        if (pending == null) return operation;
        pending.queued = true;
        return () -> {
            if (pending.claim.getAsBoolean() && channelOpen.getAsBoolean()) operation.run();
            else pending.close();
        };
    }

    private void close() {
        try {
            stream.close();
        } catch (IOException failure) {
            throw new CompletionException(failure);
        }
    }
}
