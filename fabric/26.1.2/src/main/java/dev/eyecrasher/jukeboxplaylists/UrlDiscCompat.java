package dev.eyecrasher.jukeboxplaylists;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** Server timing and stop packets for the optional URL disc mods. */
public final class UrlDiscCompat {
    private UrlDiscCompat() {}

    /** Returns -1 for other items and 0 for an unrecorded URL disc. */
    public static int durationTicks(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !id.getPath().equals("custom_record")) return -1;
        return switch (id.getNamespace()) {
            case "vinurl" -> {
                VinUrlAudio audio = vinUrlAudio(stack);
                yield audio.url().isBlank() ? 0 : UrlDiscPackets.durationTicks(audio.seconds());
            }
            default -> -1;
        };
    }

    private record VinUrlAudio(String url, int seconds, boolean loop) {}

    private static VinUrlAudio vinUrlAudio(ItemStack stack) {
        CompoundTag customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (customData.contains("music_url")) return readAudio(customData, "music_url");
        for (TypedDataComponent<?> component : stack.getComponents()) {
            var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component.type());
            if (id != null && id.getNamespace().equals("vinurl") && id.getPath().equals("audio_data")) {
                return readAudio(encode(component), "url");
            }
        }
        return readAudio(customData, "music_url");
    }

    private static VinUrlAudio readAudio(CompoundTag data, String urlKey) {
        return new VinUrlAudio(data.getStringOr(urlKey, ""), data.getIntOr("duration", 0), data.getBooleanOr("loop", false));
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
        VinUrlAudio audio = vinUrlAudio(record);
        listeners.tickVinUrl(level, pos, playing ? record : null, elapsed,
                UrlDiscPackets.vinUrlAtCenter(), restored,
                (player, offset) -> {
                    // The chunk may have stopped ticking before we could stop this listener's old stream.
                    UrlDiscPackets.vinUrl(player, pos, audio.url(), -1, false);
                    UrlDiscPackets.vinUrl(player, pos, audio.url(), offset, audio.loop());
                },
                player -> UrlDiscPackets.vinUrl(player, pos, audio.url(), -1, false));
    }

    public static void stop(Level level, BlockPos pos, ItemStack record) {
        UrlDiscPackets.stopVinUrl((ServerLevel) level, pos, vinUrlAudio(record).url());
    }
}
