package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.function.Consumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.vinurl.client.AudioHandler", "com.vinurl.client.AudioHandlerClient",
        "com.vinurl.client.SoundManager"}, remap = false)
abstract class PlaylistVinUrlDownloadCueMixin {
    @ModifyArg(method = "downloadSound", at = @At(value = "INVOKE",
            target = "Lcom/vinurl/exe/Executable$ProcessStream;subscribe(Ljava/util/function/Consumer;Ljava/util/function/Consumer;Ljava/lang/Runnable;)V"),
            index = 2, remap = false, require = 0)
    private static Runnable jukeboxPlaylists$carryCue(Runnable callback) {
        // The legacy callback also finishes caching the recording and clears its progress display.
        Consumer<Runnable> completion = PlaybackSeek.carryUrlCompletion(Runnable::run);
        return () -> completion.accept(callback);
    }

    @Inject(method = {"playSound(Ljava/lang/String;Lnet/minecraft/world/phys/Vec3;Z)V",
            "playSound(Ljava/lang/String;Lnet/minecraft/class_243;Z)V"},
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void jukeboxPlaylists$dropStoppedCue(CallbackInfo callback) {
        PlaybackSeek.UrlSeek seek = PlaybackSeek.currentUrl();
        if (seek != null && !PlaybackSeek.isCurrentUrl(seek)) callback.cancel();
    }

    @ModifyArg(method = "downloadSound", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"),
            index = 0, remap = false, require = 0)
    private static Consumer<?> jukeboxPlaylists$carryDownload(Consumer<?> callback) {
        return PlaybackSeek.carryUrl(callback);
    }

    @ModifyArg(method = "queueSound", at = @At(value = "INVOKE",
            target = "Lcom/vinurl/exe/Executable$ProcessStream$SubscriberBuilder;onComplete(Ljava/lang/Runnable;)Lcom/vinurl/exe/Executable$ProcessStream$SubscriberBuilder;"),
            index = 0, remap = false, require = 0)
    private static Runnable jukeboxPlaylists$carryLegacyQueue(Runnable callback) {
        return PlaybackSeek.carryUrl(callback);
    }

    @ModifyArg(method = "queueSound", at = @At(value = "INVOKE",
            target = "Lcom/vinurl/exe/ProcessStream$SubscriberBuilder;onComplete(Ljava/lang/Runnable;)Lcom/vinurl/exe/ProcessStream$SubscriberBuilder;"),
            index = 0, remap = false, require = 0)
    private static Runnable jukeboxPlaylists$carryQueue(Runnable callback) {
        return PlaybackSeek.carryUrl(callback);
    }
}
