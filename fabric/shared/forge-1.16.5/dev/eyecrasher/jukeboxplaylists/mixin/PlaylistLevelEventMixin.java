package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.client.PlaybackSeek;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.play.ClientPlayNetHandler;
import net.minecraft.network.play.server.SPlaySoundEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetHandler.class)
abstract class PlaylistLevelEventMixin {
    @Inject(method = "handleLevelEvent", at = @At("HEAD"), cancellable = true)
    private void jukeboxPlaylists$readSeek(SPlaySoundEventPacket packet, CallbackInfo callback) {
        if (Minecraft.getInstance().isSameThread()
                && PlaybackSeek.begin(this, packet.getPos(), packet.getType(), packet.getData())) {
            callback.cancel();
        }
    }

    @Inject(method = "handleLevelEvent", at = @At("RETURN"))
    private void jukeboxPlaylists$clearSeek(CallbackInfo callback) {
        if (Minecraft.getInstance().isSameThread()) PlaybackSeek.end();
    }
}
