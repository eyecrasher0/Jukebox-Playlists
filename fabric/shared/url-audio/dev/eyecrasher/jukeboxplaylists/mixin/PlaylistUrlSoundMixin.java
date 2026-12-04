package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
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
        BlockPos pos = jukeboxPlaylists$discPosition(sound);
        int tick = PlaybackSeek.urlOffset(pos.getX(), pos.getY(), pos.getZ());
        if (tick <= 0) return future.thenAccept(output);
        int frames = Math.max(1, (int) (tick * sound.getPitch()));
        return future.thenApplyAsync(value -> value instanceof AudioStream
                ? PlaybackSeek.seek((AudioStream) value, frames) : value).thenAccept(output);
    }

    @Unique
    private static BlockPos jukeboxPlaylists$discPosition(SoundInstance sound) {
        // Newer VinURL sounds update their spatial coordinates in the first audio tick.
        // The packet's block position is already available when the decoder opens.
        if (sound.getClass().getName().equals("com.vinurl.client.FileSound")) {
            try {
                Object pos = sound.getClass().getField("position").get(sound);
                if (pos instanceof BlockPos) return (BlockPos) pos;
            } catch (ReflectiveOperationException legacyVinUrl) {
                // Older VinURL versions expose the coordinates through SoundInstance.
            }
        }
        return new BlockPos(Mth.floor(sound.getX()), Mth.floor(sound.getY()), Mth.floor(sound.getZ()));
    }
}
