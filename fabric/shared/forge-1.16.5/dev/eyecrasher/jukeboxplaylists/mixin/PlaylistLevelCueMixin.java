package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.JukeboxResync;
import dev.eyecrasher.jukeboxplaylists.PlaybackAudience;
import dev.eyecrasher.jukeboxplaylists.PlaylistJukebox;
import dev.eyecrasher.jukeboxplaylists.Playlists;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerWorld.class)
abstract class PlaylistLevelCueMixin implements JukeboxResync.InitialCues {
    @Unique private final Map<Object, Map<UUID, Double>> jukeboxPlaylists$cues = new WeakHashMap<>();

    @Inject(method = "levelEvent", at = @At("RETURN"))
    private void jukeboxPlaylists$recordCue(PlayerEntity excluded, int event, BlockPos pos, int data, CallbackInfo ci) {
        if (event != PlaybackAudience.PLAY_EVENT || data == 0) return;
        ServerWorld level = (ServerWorld) (Object) this;
        TileEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof PlaylistJukebox) || !Playlists.hasPlaylist(level, pos)) return;
        ItemStack record = ((PlaylistJukebox) blockEntity).playlist$current();
        if (record.isEmpty()) return;
        Map<UUID, Double> recipients = new HashMap<>();
        for (ServerPlayerEntity player : level.players()) {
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
