package dev.eyecrasher.jukeboxplaylists.mixin;

import com.mojang.blaze3d.audio.Channel;
import dev.eyecrasher.jukeboxplaylists.PendingStream;
import java.util.concurrent.Executor;
import net.minecraft.client.sounds.ChannelAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChannelAccess.ChannelHandle.class)
abstract class PlaylistChannelMixin {
    @Shadow private Channel channel;

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/Executor;execute(Ljava/lang/Runnable;)V"))
    private void jukeboxPlaylists$guard(Executor executor, Runnable operation) {
        executor.execute(PendingStream.guard(operation, () -> channel != null, () -> {
            if (channel != null) ((PendingStream.Source) (Object) channel).playlist$retire();
        }));
    }
}
