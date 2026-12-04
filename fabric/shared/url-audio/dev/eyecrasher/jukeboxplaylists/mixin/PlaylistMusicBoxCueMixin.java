package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.PlaybackAudience;
import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.dannbrown.musicbox.common.content.networking.PlayCustomDiscS2CPacket", remap = false)
abstract class PlaylistMusicBoxCueMixin {
    @Shadow private BlockPos blockPos;
    @Shadow private String discUrl;

    @Inject(method = "handle", at = @At("HEAD"), remap = false)
    private void jukeboxPlaylists$beginCue(CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            PlaybackSeek.beginUrl(blockPos, PlaybackAudience.MUSIC_BOX_SEEK_EVENT, discUrl != null && !discUrl.isEmpty());
        }
    }

    @ModifyArg(method = "handle", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"),
            index = 0, remap = false)
    private Consumer<?> jukeboxPlaylists$carryCue(Consumer<?> callback) {
        return PlaybackSeek.carryUrlCompletion(callback);
    }

    @Inject(method = "handle$lambda$1", at = @At(value = "INVOKE",
            target = "Ljava/lang/Boolean;booleanValue()Z"),
            cancellable = true, remap = false, require = 0)
    private static void jukeboxPlaylists$skipReplacedSound(CallbackInfoReturnable<?> callback) {
        PlaybackSeek.UrlSeek seek = PlaybackSeek.currentUrl();
        if (seek != null && !PlaybackSeek.isCurrentUrl(seek)) callback.setReturnValue(null);
    }

    @Inject(method = "handle", at = @At("RETURN"), remap = false)
    private void jukeboxPlaylists$endCue(CallbackInfo ci) {
        PlaybackSeek.endUrl();
    }
}
