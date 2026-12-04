package dev.eyecrasher.jukeboxplaylists;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server timing and stop packets for the optional URL disc mods. */
public final class UrlDiscCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("jukebox-playlists");

    private UrlDiscCompat() {}

    /** Returns -1 for other items and 0 for an unrecorded URL disc. */
    public static int durationTicks(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !id.getPath().equals("custom_record")) return -1;
        return switch (id.getNamespace()) {
            case "musicbox" -> ticks(stack.getTag(), "song_url", "song_duration");
            case "vinurl" -> ticks(stack.getTag(), "music_url", "duration");
            default -> -1;
        };
    }

    private static int ticks(CompoundTag data, String urlKey, String durationKey) {
        if (data == null || data.getString(urlKey).isBlank()) return 0;
        int seconds = data.getInt(durationKey);
        return UrlDiscPackets.durationTicks(seconds);
    }

    public static void syncListeners(JukeboxResync listeners, ServerLevel level, BlockPos pos,
            ItemStack record, long elapsed, boolean playing, boolean restored) {
        String kind = BuiltInRegistries.ITEM.getKey(record.getItem()).getNamespace();
        CompoundTag data = record.getTag();
        if (data == null) return;
        boolean musicBox = kind.equals("musicbox");
        String key = musicBox ? "song_url" : "music_url";
        String url = data.getString(key);
        int distance = musicBox ? Math.max(1, data.contains("song_radius") ? data.getInt("song_radius") : 64) : 64;
        float pitch = musicBox && data.contains("song_pitch") ? data.getFloat("song_pitch") : 1.0f;
        boolean loop = !musicBox && data.getBoolean("loop");
        listeners.tick(level, pos, playing ? record : null, elapsed,
                (double) distance * distance, !musicBox, restored,
                (player, offset) -> {
                    // The chunk may have stopped ticking before we could stop this listener's old stream.
                    sendForListener(player, pos, kind, url, distance, pitch, loop, -1);
                    sendForListener(player, pos, kind, url, distance, pitch, loop, offset);
                },
                player -> sendForListener(player, pos, kind, url, distance, pitch, loop, -1));
    }

    private static void sendForListener(ServerPlayer player, BlockPos pos, String kind,
            String url, int distance, float pitch, boolean loop, int offset) {
        if (kind.equals("musicbox")) {
            UrlDiscPackets.musicBox(player, pos, url, distance, pitch, offset);
            return;
        }
        if (UrlDiscPackets.vinUrl(player, pos, url, offset, loop)) return;
        VinUrl.send(player, pos, url, offset);
    }

    public static void stop(Level level, BlockPos pos, ItemStack record) {
        switch (BuiltInRegistries.ITEM.getKey(record.getItem()).getNamespace()) {
            case "musicbox" -> MusicBox.stop(level, pos);
            case "vinurl" -> VinUrl.stop(level, pos, record);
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

    private static final class VinUrl {
        private static final ResourceLocation CHANNEL = new ResourceLocation("vinurl", "play_sound");

        static void send(ServerPlayer player, BlockPos pos, String url, int offset) {
            if (!ServerPlayNetworking.canSend(player, CHANNEL)) return;
            FriendlyByteBuf message = PacketByteBufs.create();
            message.writeBlockPos(pos);
            message.writeUtf(offset < 0 ? "" : url);
            JukeboxResync.markUrl(player, pos, PlaybackAudience.URL_SEEK_EVENT, offset);
            ServerPlayNetworking.send(player, CHANNEL, message);
        }

        static void stop(Level level, BlockPos pos, ItemStack record) {
            if (stopViaApi(level, pos, record)) return;
            for (ServerPlayer player : ((ServerLevel) level).players()) {
                send(player, pos, "", -1);
            }
        }

        private static boolean unavailable;

        // VinURL 2.x replaced the raw play_sound packet with a playback API.
        private static boolean stopViaApi(Level level, BlockPos pos, ItemStack record) {
            if (unavailable) return false;
            try {
                Class.forName("com.vinurl.api.VinURLSound")
                        .getMethod("stop", Level.class, ItemStack.class, BlockPos.class, boolean.class)
                        .invoke(null, level, record, pos, true);
                return true;
            } catch (ClassNotFoundException oldVersion) {
                unavailable = true;
            } catch (ReflectiveOperationException | LinkageError failure) {
                unavailable = true;
                LOGGER.warn("Could not stop VinURL jukebox audio", failure);
            }
            return false;
        }
    }
}
