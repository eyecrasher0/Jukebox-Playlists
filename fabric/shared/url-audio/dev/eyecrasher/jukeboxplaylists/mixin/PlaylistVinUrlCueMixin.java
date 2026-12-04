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
@Mixin(targets = "com.vinurl.net.ClientEvent", remap = false)
abstract class PlaylistVinUrlCueMixin {
    @Unique private static final String OWO_START_0 = "lambda$register$0(Lcom/vinurl/net/ClientEvent$PlaySoundRecord;Lio/wispforest/owo/network/ClientAccess;)V";
    @Unique private static final String OWO_START_1 = "lambda$register$1(Lcom/vinurl/net/ClientEvent$PlaySoundRecord;Lio/wispforest/owo/network/ClientAccess;)V";
    @Unique private static final String OWO_STOP = "lambda$register$2(Lcom/vinurl/net/ClientEvent$StopSoundRecord;Lio/wispforest/owo/network/ClientAccess;)V";
    @Unique private static final String FABRIC_START = "lambda$register$1(Lcom/vinurl/net/packet/PlaySoundPacket;Lnet/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking$Context;)V";
    @Unique private static final String FABRIC_STOP = "lambda$register$2(Lcom/vinurl/net/packet/StopSoundPacket;Lnet/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking$Context;)V";

    @Inject(method = {OWO_START_0, OWO_START_1, FABRIC_START}, at = @At("HEAD"), remap = false, require = 0)
    private static void jukeboxPlaylists$beginCue(@Coerce Object packet, @Coerce Object context, CallbackInfo ci) {
        PlaybackSeek.beginUrl(jukeboxPlaylists$position(packet), PlaybackAudience.URL_SEEK_EVENT, true);
    }

    @ModifyArg(method = {OWO_START_0, OWO_START_1, FABRIC_START}, at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAccept(Ljava/util/function/Consumer;)Ljava/util/concurrent/CompletableFuture;"),
            index = 0, remap = false, require = 0)
    private static Consumer<?> jukeboxPlaylists$carryCue(Consumer<?> callback) {
        return PlaybackSeek.carryUrl(callback);
    }

    @Inject(method = {OWO_START_0, OWO_START_1, FABRIC_START}, at = @At("RETURN"), remap = false, require = 0)
    private static void jukeboxPlaylists$endCue(CallbackInfo ci) {
        PlaybackSeek.endUrl();
    }

    @Inject(method = {OWO_STOP, FABRIC_STOP}, at = @At("HEAD"), remap = false, require = 0)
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
