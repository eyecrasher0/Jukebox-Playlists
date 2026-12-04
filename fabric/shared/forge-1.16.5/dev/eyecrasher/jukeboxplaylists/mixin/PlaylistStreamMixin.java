package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.audio.IAudioStream;
import net.minecraft.client.audio.AudioStreamManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AudioStreamManager.class)
abstract class PlaylistStreamMixin {
    @Inject(method = "getStream", at = @At("RETURN"), cancellable = true)
    private void jukeboxPlaylists$seek(CallbackInfoReturnable<CompletableFuture<IAudioStream>> callback) {
        float pitch = PlaybackSeek.pitch();
        int ticks = PlaybackSeek.consume();
        if (ticks > 0) {
            callback.setReturnValue(callback.getReturnValue().thenApplyAsync(stream -> PlaybackSeek.seekAtPitch(stream, ticks, pitch)));
        }
    }
}
