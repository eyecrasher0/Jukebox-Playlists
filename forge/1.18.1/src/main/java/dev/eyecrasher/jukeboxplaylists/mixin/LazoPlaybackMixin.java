package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.LazoDiscsCompat;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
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

    @Redirect(method = "finishAt", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;remove(Ljava/lang/Object;Ljava/lang/Object;)Z"), require = 0, remap = false)
    private boolean playlist$finished(Map<?, ?> active, Object key, Object value,
            @Coerce Object world, @Coerce Object position, @Coerce Object source, String reason) {
        boolean removed = active.remove(key, value);
        if (removed) LazoDiscsCompat.finished((Level) world, (BlockPos) position, value);
        return removed;
    }

    // Some LazoDiscs releases retain their completed source until the item changes.
    @Inject(method = "finishAt", at = @At("TAIL"), remap = false)
    private void playlist$finishedRetained(@Coerce Object world, @Coerce Object position,
            @Coerce Object source, String reason, CallbackInfo callback) {
        LazoDiscsCompat.finishedRetained((Level) world, (BlockPos) position, source);
    }
}
