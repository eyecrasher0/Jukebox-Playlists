package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
abstract class PlaylistSoundMixin {
    @Inject(method = "calculatePitch", at = @At("RETURN"))
    private void jukeboxPlaylists$capturePitch(CallbackInfoReturnable<Float> callback) {
        PlaybackSeek.capturePitch(callback.getReturnValueF());
    }

    @Redirect(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/audio/Sound;shouldStream()Z"))
    private boolean jukeboxPlaylists$streamDuringSeek(Sound sound) {
        return PlaybackSeek.seeking() || sound.shouldStream();
    }
}
