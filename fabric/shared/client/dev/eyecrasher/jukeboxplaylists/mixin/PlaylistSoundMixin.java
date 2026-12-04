package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import net.minecraft.client.resources.sounds.Sound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Sound.class)
abstract class PlaylistSoundMixin {
    @Inject(method = "shouldStream", at = @At("HEAD"), cancellable = true)
    private void jukeboxPlaylists$streamDuringSeek(CallbackInfoReturnable<Boolean> callback) {
        if (PlaybackSeek.seeking()) callback.setReturnValue(true);
    }
}
