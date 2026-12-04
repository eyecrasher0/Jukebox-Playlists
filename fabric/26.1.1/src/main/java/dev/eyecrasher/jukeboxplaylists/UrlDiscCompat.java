package dev.eyecrasher.jukeboxplaylists;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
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
            case "vinurl" -> {
                CompoundTag data = vinUrlData(stack, stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
                yield ticks(data, data.contains("music_url") ? "music_url" : "url", "duration");
            }
            default -> -1;
        };
    }

    private static int ticks(CompoundTag data, String urlKey, String durationKey) {
        if (data == null || data.getStringOr(urlKey, "").isBlank()) return 0;
        int seconds = data.getIntOr(durationKey, 0);
        return (seconds > 0 ? Math.min(seconds, MAX_DURATION_SECONDS) : DEFAULT_DURATION_SECONDS) * 20;
    }

    private static CompoundTag vinUrlData(ItemStack stack, CompoundTag customData) {
        if (customData.contains("music_url")) return customData;
        for (TypedDataComponent<?> component : stack.getComponents()) {
            var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component.type());
            if (id != null && id.getNamespace().equals("vinurl") && id.getPath().equals("audio_data")) {
                return encode(component);
            }
        }
        return customData;
    }

    private static <T> CompoundTag encode(TypedDataComponent<T> component) {
        var codec = component.type().codec();
        if (codec == null) return new CompoundTag();
        return codec.encodeStart(NbtOps.INSTANCE, component.value()).result()
                .filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast)
                .orElseGet(CompoundTag::new);
    }

    public static void syncListeners(JukeboxResync listeners, ServerLevel level, BlockPos pos,
            ItemStack record, long elapsed, boolean playing, boolean restored) {
        String kind = BuiltInRegistries.ITEM.getKey(record.getItem()).getNamespace();
        CompoundTag data = record.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (kind.equals("vinurl")) data = vinUrlData(record, data);
        if (data == null) return;
        String key = data.contains("music_url") ? "music_url" : "url";
        String url = data.getStringOr(key, "");
        int distance = 64;
        float pitch = 1.0f;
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
        UrlDiscPackets.vinUrl(player, pos, url, play);
    }

    public static void stop(Level level, BlockPos pos, ItemStack record) {
        switch (BuiltInRegistries.ITEM.getKey(record.getItem()).getNamespace()) {
            case "vinurl" -> VinUrl.stop(level, pos, record);
        }
    }

    private static final class VinUrl {
        private static boolean unavailable;

        static void stop(Level level, BlockPos pos, ItemStack record) {
            if (unavailable) return;
            try {
                Class.forName("com.vinurl.api.VinURLSound")
                        .getMethod("stopAt", ServerLevel.class, ItemStack.class, BlockPos.class, boolean.class)
                        .invoke(null, level, record, pos, true);
            } catch (ReflectiveOperationException | LinkageError failure) {
                unavailable = true;
                LOGGER.warn("Could not stop VinURL jukebox audio", failure);
            }
        }
    }
}
