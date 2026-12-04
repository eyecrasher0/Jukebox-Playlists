package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.UrlSongPlayer;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(JukeboxSongPlayer.class)
abstract class PlaylistUrlSongMixin implements UrlSongPlayer {
    @Unique private int playlist$duration = -1;

    @Override
    public void playlist$withDuration(int duration, Runnable operation) {
        int previous = playlist$duration;
        playlist$duration = duration;
        try {
            operation.run();
        } finally {
            playlist$duration = previous;
        }
    }

    @Redirect(method = {"tick", "setSongWithoutPlaying"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/JukeboxSong;hasFinished(J)Z"))
    private boolean playlist$hasFinished(JukeboxSong song, long elapsed) {
        return playlist$duration >= 0 ? elapsed >= playlist$duration : song.hasFinished(elapsed);
    }
}
