package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SoundEngine.class)
abstract class PlaylistUrlSoundMixin {
    @Redirect(method = "play", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> jukeboxPlaylists$seekUrl(CompletableFuture<?> future,
            Consumer<Object> output, SoundInstance sound) {
        String type = sound.getClass().getName();
        if (!type.startsWith("com.vinurl.") && !type.startsWith("com.dannbrown.musicbox.")) {
            return future.thenAccept(output);
        }
        int x = Mth.floor(sound.getX());
        int y = Mth.floor(sound.getY());
        int z = Mth.floor(sound.getZ());
        int tick = PlaybackSeek.urlOffset(x, y, z);
        if (tick <= 0) return future.thenAccept(output);
        int frames = Math.max(1, (int) (tick * sound.getPitch()));
        return future.thenApplyAsync(value -> value instanceof AudioStream
                ? PlaybackSeek.seek((AudioStream) value, frames) : value).thenAccept(output);
    }
}
