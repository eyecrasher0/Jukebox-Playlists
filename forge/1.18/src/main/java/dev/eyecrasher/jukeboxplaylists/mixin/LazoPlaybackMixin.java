package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.LazoDiscsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hooks for silent restoration and accepted LazoDiscs track completion. */
@Pseudo
@Mixin(targets = "com.eyecrasher.lazodiscs.server.JukeboxPlaybackManager", remap = false)
public abstract class LazoPlaybackMixin {
    @Inject(method = "onJukeboxItemChanged", at = @At("HEAD"), cancellable = true, remap = false)
    private void playlist$restoreSilently(@Coerce Object world, @Coerce Object position,
            @Coerce Object stack, String reason, CallbackInfo callback) {
        if (LazoDiscsCompat.restoringSilently((Level) world, (BlockPos) position)) callback.cancel();
    }

    // Some LazoDiscs releases retain their completed source until the item changes.
    @Inject(method = "finishAt", at = @At("TAIL"), remap = false)
    private void playlist$finishedRetained(@Coerce Object world, @Coerce Object position,
            @Coerce Object source, String reason, CallbackInfo callback) {
        LazoDiscsCompat.finishedRetained((Level) world, (BlockPos) position, source);
    }
}
