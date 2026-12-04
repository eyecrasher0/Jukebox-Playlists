package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "com.vinurl.client.AudioHandler", remap = false)
abstract class PlaylistVinUrlDownloadCueMixin {
    @ModifyArg(method = "downloadSound", at = @At(value = "INVOKE",
            target = "Lcom/vinurl/exe/Executable$ProcessStream;subscribe(Ljava/util/function/Consumer;Ljava/util/function/Consumer;Ljava/lang/Runnable;)V"),
            index = 2, remap = false, require = 0)
    private static Runnable jukeboxPlaylists$carryCue(Runnable callback) {
        return PlaybackSeek.carryUrl(callback);
    }
}
