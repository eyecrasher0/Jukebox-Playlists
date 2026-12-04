package dev.eyecrasher.jukeboxplaylists;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class JukeboxResync {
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
        audience.update(record, elapsed, restored, level.players(),
                player -> player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < rangeSquared, start, stop);
    }

    public static void markUrl(ServerPlayer player, BlockPos pos, int offset) {
        send(player, pos, PlaybackAudience.URL_SEEK_EVENT, offset);
    }

    private static void send(ServerPlayer player, BlockPos pos, int event, int data) {
        player.connection.send(new ClientboundLevelEventPacket(event, pos, data, false));
    }
}
