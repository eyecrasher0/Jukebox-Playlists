package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.PlaybackAudience;
import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.vinurl.VinURLClient", "com.vinurl.client.VinURLClient"}, remap = false)
abstract class PlaylistLegacyVinUrlCueMixin {
    @Unique private static final String NAMED = "lambda$onInitializeClient$1(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/Minecraft;Ljava/lang/String;Ljava/lang/String;)V";
    @Unique private static final String INTERMEDIARY = "lambda$onInitializeClient$1(Lnet/minecraft/class_243;Lnet/minecraft/class_310;Ljava/lang/String;Ljava/lang/String;)V";

    @Inject(method = {NAMED, INTERMEDIARY}, at = @At("HEAD"), remap = false, require = 0)
    private void jukeboxPlaylists$beginCue(Vec3 position, Minecraft client, String url, String file, CallbackInfo ci) {
        BlockPos pos = new BlockPos(Mth.floor(position.x), Mth.floor(position.y), Mth.floor(position.z));
        PlaybackSeek.beginUrl(pos, PlaybackAudience.URL_SEEK_EVENT, !url.isEmpty());
    }

    @ModifyArg(method = {NAMED, INTERMEDIARY}, at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"),
            index = 0, remap = false, require = 0)
    private Consumer<?> jukeboxPlaylists$carryCue(Consumer<?> callback) {
        return PlaybackSeek.carryUrl(callback);
    }

    @Inject(method = {NAMED, INTERMEDIARY}, at = @At("RETURN"), remap = false, require = 0)
    private void jukeboxPlaylists$endCue(CallbackInfo ci) {
        PlaybackSeek.endUrl();
    }
}
