package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.PendingStream;
import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.Collections;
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
    @Unique private final Map<ISound, Object> jukeboxPlaylists$pending =
            Collections.synchronizedMap(new IdentityHashMap<>());

    @Inject(method = "stop(Lnet/minecraft/client/audio/ISound;)V", at = @At("HEAD"))
    private void jukeboxPlaylists$cancel(ISound sound, CallbackInfo callback) {
        jukeboxPlaylists$pending.remove(sound);
    }

    @Inject(method = "stopAll", at = @At("HEAD"))
    private void jukeboxPlaylists$cancelAll(CallbackInfo callback) {
        jukeboxPlaylists$pending.clear();
    }

    @Redirect(method = "play", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> jukeboxPlaylists$seek(CompletableFuture<?> future, Consumer<Object> output, ISound sound) {
        jukeboxPlaylists$pending.remove(sound);
        float pitch = PlaybackSeek.pitch();
        int ticks = PlaybackSeek.consume();
        if (ticks <= 0) return future.thenAccept(output);

        Object request = new Object();
        jukeboxPlaylists$pending.put(sound, request);
        return future.thenApplyAsync(value -> value instanceof IAudioStream
                ? PlaybackSeek.seekAtPitch((IAudioStream) value, ticks, pitch) : value).thenAccept(value -> {
            if (value instanceof IAudioStream) {
                IAudioStream stream = (IAudioStream) value;
                PendingStream.submit(stream::close, () -> jukeboxPlaylists$pending.remove(sound, request),
                        () -> output.accept(stream));
            } else if (jukeboxPlaylists$pending.remove(sound, request)) {
                output.accept(value);
            }
        }).whenComplete((unused, failure) -> {
            if (failure != null) jukeboxPlaylists$pending.remove(sound, request);
        });
    }
}
