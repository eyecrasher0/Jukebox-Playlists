package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.PlaybackAudience;
import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import java.lang.reflect.RecordComponent;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"com.vinurl.net.ClientEvent", "com.vinurl.client.VinURLClient"}, remap = false)
abstract class PlaylistVinUrlCueMixin {
    @Unique private static final String OWO_START_0 = "lambda$register$0(Lcom/vinurl/net/ClientEvent$PlaySoundRecord;Lio/wispforest/owo/network/ClientAccess;)V";
    @Unique private static final String OWO_START_1 = "lambda$register$1(Lcom/vinurl/net/ClientEvent$PlaySoundRecord;Lio/wispforest/owo/network/ClientAccess;)V";
    @Unique private static final String OWO_STOP = "lambda$register$2(Lcom/vinurl/net/ClientEvent$StopSoundRecord;Lio/wispforest/owo/network/ClientAccess;)V";
    @Unique private static final String OWO_LEGACY = "lambda$onInitializeClient$3(Lcom/vinurl/util/Networking$PlaySoundRecord;Lio/wispforest/owo/network/ClientAccess;)V";

    @Inject(method = {OWO_START_0, OWO_START_1}, at = @At("HEAD"), remap = false, require = 0)
    private static void jukeboxPlaylists$beginCue(@Coerce Object packet, @Coerce Object context, CallbackInfo ci) {
        PlaybackSeek.beginUrl(jukeboxPlaylists$position(packet), PlaybackAudience.URL_SEEK_EVENT, true);
    }

    @Inject(method = OWO_LEGACY, at = @At("HEAD"), remap = false, require = 0)
    private static void jukeboxPlaylists$beginLegacyCue(@Coerce Object packet, @Coerce Object context, CallbackInfo ci) {
        try {
            String url = (String) packet.getClass().getMethod("url").invoke(packet);
            PlaybackSeek.beginUrl(jukeboxPlaylists$position(packet), PlaybackAudience.URL_SEEK_EVENT, !url.isEmpty());
        } catch (ReflectiveOperationException failure) {
            PlaybackSeek.endUrl();
        }
    }

    @ModifyArg(method = {OWO_START_0, OWO_START_1, OWO_LEGACY}, at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"),
            index = 0, remap = false, require = 0)
    private static Consumer<?> jukeboxPlaylists$carryCue(Consumer<?> callback) {
        return PlaybackSeek.carryUrl(callback);
    }

    @Inject(method = {OWO_START_0, OWO_START_1, OWO_LEGACY}, at = @At("RETURN"), remap = false, require = 0)
    private static void jukeboxPlaylists$endCue(CallbackInfo ci) {
        PlaybackSeek.endUrl();
    }

    @Inject(method = OWO_STOP, at = @At("HEAD"), remap = false, require = 0)
    private static void jukeboxPlaylists$stopCue(@Coerce Object packet, @Coerce Object context, CallbackInfo ci) {
        PlaybackSeek.beginUrl(jukeboxPlaylists$position(packet), PlaybackAudience.URL_SEEK_EVENT, false);
    }

    @Unique
    private static BlockPos jukeboxPlaylists$position(Object packet) {
        for (RecordComponent component : packet.getClass().getRecordComponents()) {
            if (component.getType() == BlockPos.class) {
                try {
                    return (BlockPos) component.getAccessor().invoke(packet);
                } catch (ReflectiveOperationException failure) {
                    return null;
                }
            }
        }
        return null;
    }
}
