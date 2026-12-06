package dev.eyecrasher.jukeboxplaylists.mixin;

import net.minecraft.client.audio.SoundSource;
import dev.eyecrasher.jukeboxplaylists.PendingStream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundSource.class)
abstract class PlaylistChannelStateMixin implements PendingStream.Source {
    @Unique private boolean playlist$retired;

    @Override
    public void playlist$retire() {
        playlist$retired = true;
    }

    @Inject(method = "stopped", at = @At("HEAD"), cancellable = true)
    private void playlist$releaseOnTick(CallbackInfoReturnable<Boolean> callback) {
        if (playlist$retired) callback.setReturnValue(true);
    }
}
