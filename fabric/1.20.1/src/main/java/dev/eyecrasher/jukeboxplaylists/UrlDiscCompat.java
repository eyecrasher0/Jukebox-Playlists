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
            case "vinurl" -> ticks(stack.getTag(), "music_url", "duration");
            default -> -1;
        };
    }

    private static int ticks(CompoundTag data, String urlKey, String durationKey) {
        if (data == null || data.getString(urlKey).isBlank()) return 0;
        int seconds = data.getInt(durationKey);
        return (seconds > 0 ? Math.min(seconds, MAX_DURATION_SECONDS) : DEFAULT_DURATION_SECONDS) * 20;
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

        static void stop(Level level, BlockPos pos, ItemStack record) {
            if (stopViaApi(level, pos, record)) return;
            for (ServerPlayer player : ((ServerLevel) level).players()) {
                if (ServerPlayNetworking.canSend(player, CHANNEL)) {
                    FriendlyByteBuf message = PacketByteBufs.create();
                    message.writeBlockPos(pos);
                    message.writeUtf("");
                    ServerPlayNetworking.send(player, CHANNEL, message);
                }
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
