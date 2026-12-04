package dev.eyecrasher.jukeboxplaylists;

import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class JukeboxResync {
    public interface InitialCues {
        Map<UUID, Double> playlist$takeCue(Object record);
    }

    private final PlaybackAudience<ServerPlayer> audience = new PlaybackAudience<>();

    public void tick(ServerLevel level, BlockPos pos, Object record, long elapsed, int song,
            int stopEvent, boolean restored) {
        tick(level, pos, record, elapsed, PlaybackAudience.HEARING_DISTANCE_SQUARED, restored,
                (player, offset) -> {
                    send(player, pos, PlaybackAudience.SEEK_EVENT, offset);
                    send(player, pos, PlaybackAudience.PLAY_EVENT, song);
                },
                player -> send(player, pos, stopEvent, 0));
    }

    public void tick(ServerLevel level, BlockPos pos, Object record, long elapsed,
            double rangeSquared, boolean restored, BiConsumer<ServerPlayer, Integer> start,
            Consumer<ServerPlayer> stop) {
        Map<UUID, Double> cue = ((InitialCues) (Object) level).playlist$takeCue(record);
        audience.update(record, elapsed, restored || cue == null ? null
                        : player -> cue.getOrDefault(player.getUUID(), Double.POSITIVE_INFINITY) < rangeSquared,
                level::players, player -> player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < rangeSquared,
                start, player -> {
                    if (level.players().contains(player)) stop.accept(player);
                });
    }

    static void markUrl(ServerPlayer player, BlockPos pos, int event, int offset) {
        if (offset > 0) send(player, pos, event, offset);
    }

    private static void send(ServerPlayer player, BlockPos pos, int event, int data) {
        player.connection.send(new ClientboundLevelEventPacket(event, pos, data, false));
    }
}
