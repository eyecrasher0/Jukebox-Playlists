package dev.eyecrasher.jukeboxplaylists;

import net.minecraft.util.math.BlockPos;
import net.minecraft.network.play.server.SPlaySoundEventPacket;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.entity.player.ServerPlayerEntity;

public final class JukeboxResync {
    private final PlaybackAudience<ServerPlayerEntity> audience = new PlaybackAudience<>();

    public void tick(ServerWorld level, BlockPos pos, Object record, long elapsed, int song,
            int stopEvent, boolean restored) {
        audience.update(record, elapsed, restored, level.players(),
                player -> player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ())
                        < PlaybackAudience.HEARING_DISTANCE_SQUARED,
                (player, offset) -> {
                    send(player, pos, PlaybackAudience.SEEK_EVENT, offset);
                    send(player, pos, PlaybackAudience.PLAY_EVENT, song);
                },
                player -> send(player, pos, stopEvent, 0));
    }

    private static void send(ServerPlayerEntity player, BlockPos pos, int event, int data) {
        player.connection.send(new SPlaySoundEventPacket(event, pos, data, false));
    }
}
