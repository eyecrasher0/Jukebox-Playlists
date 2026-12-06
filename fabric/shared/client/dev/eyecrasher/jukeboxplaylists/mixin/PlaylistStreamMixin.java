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
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
abstract class PlaylistStreamMixin {
    @Unique private final Map<SoundInstance, PendingStream> jukeboxPlaylists$pending =
            Collections.synchronizedMap(new IdentityHashMap<>());

    @Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"))
    private void jukeboxPlaylists$cancel(SoundInstance sound, CallbackInfo callback) {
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
    private CompletableFuture<Void> jukeboxPlaylists$seek(CompletableFuture<AudioStream> future,
            Consumer<AudioStream> output, SoundInstance sound) {
        PendingStream previous = jukeboxPlaylists$pending.remove(sound);
        if (previous != null) previous.cancel();
        PlaybackSeek.UrlSeek url = sound instanceof PlaybackSeek.UrlSound
                ? ((PlaybackSeek.UrlSound) sound).playlist$urlSeek() : null;
        float pitch = url == null ? PlaybackSeek.pitch() : url.pitch();
        int ticks = url == null ? PlaybackSeek.consume() : 0;
        if (url == null && ticks <= 0) return future.thenAccept(output);

        PendingStream request = new PendingStream();
        jukeboxPlaylists$pending.put(sound, request);
        return future.thenApplyAsync(stream -> {
            int offset = url == null ? ticks : PlaybackSeek.urlOffset(url);
            return offset > 0 ? PlaybackSeek.seekAtPitch(stream, offset, pitch) : stream;
        }).thenAccept(stream -> request.submit(stream, () -> jukeboxPlaylists$claim(sound, request, url),
                () -> output.accept(stream))).whenComplete((unused, failure) -> {
            if (failure != null) {
                jukeboxPlaylists$claim(sound, request, url);
                request.cancel();
            }
        });
    }

    @Unique
    private boolean jukeboxPlaylists$claim(SoundInstance sound, PendingStream request, PlaybackSeek.UrlSeek url) {
        boolean current = jukeboxPlaylists$pending.remove(sound, request);
        boolean urlCurrent = url == null || PlaybackSeek.finishUrl(url);
        return current && urlCurrent;
    }
}
