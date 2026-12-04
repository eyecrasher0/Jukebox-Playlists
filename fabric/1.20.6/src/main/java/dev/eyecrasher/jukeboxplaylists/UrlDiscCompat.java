package dev.eyecrasher.jukeboxplaylists;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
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
            case "vinurl" -> ticks(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(), "music_url", "duration");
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
        CompoundTag data = record.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (data == null) return;
        String url = data.getString("music_url");
        listeners.tick(level, pos, playing ? record : null, elapsed,
                PlaybackAudience.HEARING_DISTANCE_SQUARED, restored,
                (player, offset) -> {
                    // The chunk may have stopped ticking before we could stop this listener's old stream.
                    VinUrl.send(player, pos, url, -1);
                    VinUrl.send(player, pos, url, offset);
                },
                player -> VinUrl.send(player, pos, url, -1));
    }

    public static void stop(Level level, BlockPos pos, ItemStack record) {
        switch (BuiltInRegistries.ITEM.getKey(record.getItem()).getNamespace()) {
            case "vinurl" -> VinUrl.stop(level, pos, record);
        }
    }

    private static final class VinUrl {
        private static boolean unavailable;

        static void send(ServerPlayer player, BlockPos pos, String url, int offset) {
            if (unavailable) return;
            try {
                Class<?> type = Class.forName("com.vinurl.VinURL$PlaySoundPayload");
                CustomPacketPayload message = (CustomPacketPayload) type.getConstructor(BlockPos.class, String.class)
                        .newInstance(pos, offset < 0 ? "" : url);
                if (ServerPlayNetworking.canSend(player, message.type())) {
                    JukeboxResync.markUrl(player, pos, PlaybackAudience.URL_SEEK_EVENT, offset);
                    ServerPlayNetworking.send(player, message);
                }
            } catch (ReflectiveOperationException | LinkageError failure) {
                unavailable = true;
                LOGGER.warn("Could not refresh VinURL audio for a listener", failure);
            }
        }

        static void stop(Level level, BlockPos pos, ItemStack record) {
            if (unavailable) return;
            try {
                Class<?> type = Class.forName("com.vinurl.VinURL$PlaySoundPayload");
                CustomPacketPayload message = (CustomPacketPayload) type.getConstructor(BlockPos.class, String.class)
                        .newInstance(pos, "");
                for (ServerPlayer player : ((ServerLevel) level).players()) {
                    if (ServerPlayNetworking.canSend(player, message.type())) {
                        ServerPlayNetworking.send(player, message);
                    }
                }
            } catch (ReflectiveOperationException | LinkageError failure) {
                unavailable = true;
                LOGGER.warn("Could not stop VinURL jukebox audio", failure);
            }
        }
    }
}
