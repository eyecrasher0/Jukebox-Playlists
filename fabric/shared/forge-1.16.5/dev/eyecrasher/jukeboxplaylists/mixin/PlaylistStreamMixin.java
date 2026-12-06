package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.PendingStream;
import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.audio.IAudioStream;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
abstract class PlaylistStreamMixin {
    @Unique private final Map<ISound, PendingStream> jukeboxPlaylists$pending =
            Collections.synchronizedMap(new IdentityHashMap<>());

    @Inject(method = "stop(Lnet/minecraft/client/audio/ISound;)V", at = @At("HEAD"))
    private void jukeboxPlaylists$cancel(ISound sound, CallbackInfo callback) {
        PendingStream previous = jukeboxPlaylists$pending.remove(sound);
        if (previous != null) previous.cancel();
    }

    @Inject(method = "stopAll", at = @At("HEAD"))
    private void jukeboxPlaylists$cancelAll(CallbackInfo callback) {
        List<PendingStream> pending;
        synchronized (jukeboxPlaylists$pending) {
            pending = new ArrayList<>(jukeboxPlaylists$pending.values());
            jukeboxPlaylists$pending.clear();
        }
        pending.forEach(PendingStream::cancel);
    }

    @Redirect(method = "play", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;",
            ordinal = 1))
    private CompletableFuture<Void> jukeboxPlaylists$seek(CompletableFuture<IAudioStream> future, Consumer<IAudioStream> output, ISound sound) {
        PendingStream previous = jukeboxPlaylists$pending.remove(sound);
        if (previous != null) previous.cancel();
        float pitch = PlaybackSeek.pitch();
        int ticks = PlaybackSeek.consume();
        if (ticks <= 0) return future.thenAccept(output);

        PendingStream request = new PendingStream();
        jukeboxPlaylists$pending.put(sound, request);
        return future.thenApplyAsync(stream -> PlaybackSeek.seekAtPitch(stream, ticks, pitch))
                .thenAccept(stream -> request.submit(stream::close, () -> jukeboxPlaylists$pending.remove(sound, request),
                        () -> output.accept(stream)))
                .whenComplete((unused, failure) -> {
                    if (failure != null) {
                        jukeboxPlaylists$pending.remove(sound, request);
                        request.cancel();
                    }
                });
    }
}
