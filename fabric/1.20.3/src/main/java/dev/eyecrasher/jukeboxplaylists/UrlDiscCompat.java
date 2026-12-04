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

/** Server timing and stop packets for the optional URL disc mods. */
public final class UrlDiscCompat {
    private static final int DEFAULT_DURATION_SECONDS = 5 * 60;
    private static final int MAX_DURATION_SECONDS = 60 * 60;

    private UrlDiscCompat() {}

    /** Returns -1 for other items and 0 for an unrecorded URL disc. */
    public static int durationTicks(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !id.getPath().equals("custom_record")) return -1;
        return switch (id.getNamespace()) {
            case "vinurl" -> ticks(stack.getTag(), "music_url", "duration");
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
        CompoundTag data = record.getTag();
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
            for (ServerPlayer player : ((ServerLevel) level).players()) {
                send(player, pos, "", -1);
            }
        }
    }
}
