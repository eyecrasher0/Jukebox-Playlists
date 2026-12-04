package dev.eyecrasher.jukeboxplaylists;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class JukeboxResync {
    public interface InitialCues {
        Map<Integer, Vec3> playlist$takeCue(Object record);
    }

    private final PlaybackAudience<ServerPlayer> audience = new PlaybackAudience<>();

    public boolean tracks(Object record) {
        return audience.tracks(record);
    }

    public boolean release(Object record) {
        return audience.release(record);
    }

    public void tick(ServerLevel level, BlockPos pos, Object record, long elapsed, int song,
            int stopEvent, boolean restored) {
        tick(level, pos, record, elapsed, PlaybackAudience.HEARING_DISTANCE_SQUARED, false, restored,
                (player, offset) -> {
                    send(player, pos, PlaybackAudience.SEEK_EVENT, offset);
                    send(player, pos, PlaybackAudience.PLAY_EVENT, song);
                },
                player -> send(player, pos, stopEvent, 0));
    }

    public void tick(ServerLevel level, BlockPos pos, Object record, long elapsed,
            double rangeSquared, boolean centered, boolean restored, BiConsumer<ServerPlayer, Integer> start,
            Consumer<ServerPlayer> stop) {
        tick(level, pos, record, elapsed, rangeSquared, centered, centered, restored, start, stop);
    }

    public void tickVinUrl(ServerLevel level, BlockPos pos, Object record, long elapsed,
            boolean centered, boolean restored, BiConsumer<ServerPlayer, Integer> start, Consumer<ServerPlayer> stop) {
        tick(level, pos, record, elapsed, PlaybackAudience.HEARING_DISTANCE_SQUARED, centered, true, restored, start, stop);
    }

    private void tick(ServerLevel level, BlockPos pos, Object record, long elapsed,
            double rangeSquared, boolean centered, boolean inclusive, boolean restored,
            BiConsumer<ServerPlayer, Integer> start, Consumer<ServerPlayer> stop) {
        Map<Integer, Vec3> cue = ((InitialCues) (Object) level).playlist$takeCue(record);
        double center = centered ? 0.5 : 0.0;
        double x = pos.getX() + center;
        double y = pos.getY() + center;
        double z = pos.getZ() + center;
        Predicate<Vec3> inRange = position -> {
            double distance = position.distanceToSqr(x, y, z);
            return inclusive ? distance <= rangeSquared : distance < rangeSquared;
        };
        audience.update(level.getGameTime(), record, elapsed, restored || cue == null ? null : player -> {
                    Vec3 position = cue.get(player.getId());
                    return position != null && inRange.test(position);
                },
                level::players, player -> inRange.test(player.position()),
                start, player -> {
                    if (level.players().contains(player)) stop.accept(player);
                });
    }

    static void markUrl(ServerPlayer player, BlockPos pos, int event, int offset) {
        if (offset >= 0) send(player, pos, event, offset);
    }

    private static void send(ServerPlayer player, BlockPos pos, int event, int data) {
        player.connection.send(new ClientboundLevelEventPacket(event, pos, data, false));
    }
}
