package dev.eyecrasher.jukeboxplaylists;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server timing and stop packets for the optional URL disc mods. */
public final class UrlDiscCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("jukebox-playlists");
    private static final int DEFAULT_DURATION_SECONDS = 5 * 60;
    private static final int MAX_DURATION_SECONDS = 60 * 60;

    private UrlDiscCompat() {}

    /** Returns -1 for other items and 0 for an unrecorded URL disc. */
    public static int durationTicks(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !id.getPath().equals("custom_record")) return -1;
        return switch (id.getNamespace()) {
            case "musicbox" -> ticks(stack.getTag(), "song_url", "song_duration");
            default -> -1;
        };
    }

    private static int ticks(CompoundTag data, String urlKey, String durationKey) {
        if (data == null || data.getString(urlKey).isBlank()) return 0;
        int seconds = data.getInt(durationKey);
        return (seconds > 0 ? Math.min(seconds, MAX_DURATION_SECONDS) : DEFAULT_DURATION_SECONDS) * 20;
    }

    public static void syncListeners(JukeboxResync listeners, ServerLevel level, BlockPos pos,
            ItemStack record, long elapsed, boolean playing, boolean restored) {
        String kind = BuiltInRegistries.ITEM.getKey(record.getItem()).getNamespace();
        CompoundTag data = record.getTag();
        if (data == null) return;
        String key = "song_url";
        String url = data.getString(key);
        int distance = Math.max(1, data.contains("song_radius") ? data.getInt("song_radius") : 64);
        float pitch = data.contains("song_pitch") ? data.getFloat("song_pitch") : 1.0f;
        listeners.tick(level, pos, playing ? record : null, elapsed,
                (double) distance * distance, restored,
                (player, offset) -> {
                    // The chunk may have stopped ticking before we could stop this listener's old stream.
                    sendForListener(player, pos, kind, url, distance, pitch, false);
                    JukeboxResync.markUrl(player, pos, offset);
                    sendForListener(player, pos, kind, url, distance, pitch, true);
                },
                player -> {
                    JukeboxResync.markUrl(player, pos, 0);
                    sendForListener(player, pos, kind, url, distance, pitch, false);
                });
    }

    private static void sendForListener(ServerPlayer player, BlockPos pos, String kind,
            String url, int distance, float pitch, boolean play) {
        UrlDiscPackets.musicBox(player, pos, play ? url : "", play ? distance : 0, pitch);
    }

    public static void stop(Level level, BlockPos pos, ItemStack record) {
        switch (BuiltInRegistries.ITEM.getKey(record.getItem()).getNamespace()) {
            case "musicbox" -> MusicBox.stop(level, pos);
        }
    }

    private static final class MusicBox {
        private static boolean unavailable;

        static void stop(Level level, BlockPos pos) {
            if (unavailable) return;
            try {
                Class<?> network = Class.forName("com.dannbrown.musicbox.common.init.ModNetwork");
                Object channel = network.getField("CHANNEL").get(null);
                Class<?> packet = Class.forName("com.dannbrown.musicbox.common.content.networking.PlayCustomDiscS2CPacket");
                Class<?> packetType = Class.forName("com.dannbrown.deltaboxlib.common.registrate.network.NetworkPacket");
                Object message = packet.getConstructor(BlockPos.class, String.class, int.class, float.class)
                        .newInstance(pos, "", 0, 1.0f);
                channel.getClass().getMethod("sendToAllClientPlayersInRange",
                        Level.class, BlockPos.class, double.class, packetType)
                        .invoke(channel, level, pos, Double.POSITIVE_INFINITY, message);
            } catch (ReflectiveOperationException | LinkageError failure) {
                unavailable = true;
                LOGGER.warn("Could not stop Music Box jukebox audio", failure);
            }
        }
    }
}
