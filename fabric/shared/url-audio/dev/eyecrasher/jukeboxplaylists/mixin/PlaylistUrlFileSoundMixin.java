package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.vinurl.FileSound", "com.vinurl.client.FileSound", "com.vinurl.sound.FileSound",
        "com.dannbrown.musicbox.common.lib.main.FileSound"}, remap = false)
abstract class PlaylistUrlFileSoundMixin implements PlaybackSeek.UrlSound {
    @Unique private PlaybackSeek.UrlSeek jukeboxPlaylists$urlSeek;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void jukeboxPlaylists$bindSeek(CallbackInfo ci) {
        jukeboxPlaylists$urlSeek = PlaybackSeek.currentUrl();
    }

    @Override
    public PlaybackSeek.UrlSeek playlist$urlSeek() {
        return jukeboxPlaylists$urlSeek;
    }
}
