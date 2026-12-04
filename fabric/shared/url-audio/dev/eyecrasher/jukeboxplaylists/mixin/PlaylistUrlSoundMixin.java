package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SoundEngine.class)
abstract class PlaylistUrlSoundMixin {
    @Redirect(method = "play", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> jukeboxPlaylists$seekUrl(CompletableFuture<?> future,
            Consumer<Object> output, SoundInstance sound) {
        if (!(sound instanceof PlaybackSeek.UrlSound)) return future.thenAccept(output);
        PlaybackSeek.UrlSeek seek = ((PlaybackSeek.UrlSound) sound).playlist$urlSeek();
        if (seek == null) return future.thenAccept(output);
        float pitch = sound.getPitch();
        return future.thenApplyAsync(value -> {
            if (!(value instanceof AudioStream)) return value;
            int tick = PlaybackSeek.takeUrl(seek);
            return tick > 0 ? PlaybackSeek.seek((AudioStream) value, Math.max(1, (int) (tick * pitch))) : value;
        }).thenAccept(output);
    }
}
