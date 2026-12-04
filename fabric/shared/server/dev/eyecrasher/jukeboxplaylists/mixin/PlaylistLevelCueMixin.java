package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.JukeboxResync;
import dev.eyecrasher.jukeboxplaylists.PlaybackAudience;
import dev.eyecrasher.jukeboxplaylists.PlaylistJukebox;
import dev.eyecrasher.jukeboxplaylists.Playlists;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class PlaylistLevelCueMixin implements JukeboxResync.InitialCues {
    @Unique private final Map<Object, Map<UUID, Double>> jukeboxPlaylists$cues = new WeakHashMap<>();

    @Inject(method = "levelEvent", at = @At("RETURN"))
    private void jukeboxPlaylists$recordCue(@Coerce Object excluded, int event, BlockPos pos, int data, CallbackInfo ci) {
        if (event != PlaybackAudience.PLAY_EVENT) return;
        ServerLevel level = (ServerLevel) (Object) this;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof PlaylistJukebox) || !Playlists.hasPlaylist(level, pos)) return;
        ItemStack record = ((PlaylistJukebox) blockEntity).playlist$current();
        if (record.isEmpty()) return;
        Map<UUID, Double> recipients = new HashMap<>();
        for (ServerPlayer player : level.players()) {
            if (player != excluded) {
                recipients.put(player.getUUID(), player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()));
            }
        }
        jukeboxPlaylists$cues.put(record, recipients);
    }

    @Override
    public Map<UUID, Double> playlist$takeCue(Object record) {
        return jukeboxPlaylists$cues.remove(record);
    }
}
