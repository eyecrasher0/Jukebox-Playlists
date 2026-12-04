package dev.eyecrasher.jukeboxplaylists;

import java.util.Map;
import net.minecraft.util.math.BlockPos;
import net.minecraft.network.play.server.SPlaySoundEventPacket;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.entity.player.ServerPlayerEntity;

public final class JukeboxResync {
    public interface InitialCues {
        Map<Integer, Double> playlist$takeCue(Object record);
    }

    private final PlaybackAudience<ServerPlayerEntity> audience = new PlaybackAudience<>();

    public boolean release(Object record) {
        return audience.release(record);
    }

    public void tick(ServerWorld level, BlockPos pos, Object record, long elapsed, int song,
            int stopEvent, boolean restored) {
        Map<Integer, Double> cue = ((InitialCues) (Object) level).playlist$takeCue(record);
        audience.update(level.getGameTime(), record, elapsed, restored || cue == null ? null : player ->
                        cue.getOrDefault(player.getId(), Double.POSITIVE_INFINITY) < PlaybackAudience.HEARING_DISTANCE_SQUARED,
                level::players,
                player -> player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ())
                        < PlaybackAudience.HEARING_DISTANCE_SQUARED,
                (player, offset) -> {
                    send(player, pos, PlaybackAudience.SEEK_EVENT, offset);
                    send(player, pos, PlaybackAudience.PLAY_EVENT, song);
                },
                player -> {
                    if (level.players().contains(player)) send(player, pos, stopEvent, 0);
                });
    }

    private static void send(ServerPlayerEntity player, BlockPos pos, int event, int data) {
        player.connection.send(new SPlaySoundEventPacket(event, pos, data, false));
    }
}
