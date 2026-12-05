package dev.eyecrasher.jukeboxplaylists;

import java.lang.reflect.Constructor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Optional point-to-point adapters for the disc mods' native audio messages. */
final class UrlDiscPackets {
    private static final Logger LOGGER = LoggerFactory.getLogger("jukebox-playlists");
    private static boolean noOwo;
    private static boolean noMusicBox;
    private static VinUrlPackets vinUrlPackets;

    private UrlDiscPackets() {}

    static int durationTicks(int seconds) {
        return (int) Math.min((seconds > 0 ? seconds : 5 * 60) * 20L, Integer.MAX_VALUE);
    }

    static boolean vinUrl(ServerPlayer player, BlockPos pos, String url, int offset, boolean loop) {
        if (noOwo) return false;
        boolean start = offset >= 0;
        try {
            VinUrlPackets packets = vinUrlPackets();
            Object channel = Class.forName("com.vinurl.util.Constants").getField("NETWORK_CHANNEL").get(null);
            if (!canSend(channel, player)) return true;
            Object recipient = channel.getClass().getMethod("serverHandle", Player.class).invoke(channel, player);
            Object payload = packets.start() == packets.stop()
                    ? packets.start().getConstructor(BlockPos.class, String.class, boolean.class)
                            .newInstance(pos, start ? url : "", start && loop)
                    : vinUrlRecord(start ? packets.start() : packets.stop(), pos, url, start, loop);
            var send = recipient.getClass().getMethod("send", Record.class);
            JukeboxResync.markUrl(player, pos, PlaybackAudience.URL_SEEK_EVENT, offset);
            send.invoke(recipient, payload);
            return true;
        } catch (ClassNotFoundException oldVersion) {
            if (start) noOwo = true;
            return false;
        } catch (ReflectiveOperationException | LinkageError failure) {
            noOwo = true;
            LOGGER.warn("Could not refresh VinURL audio for a listener", failure);
            return false;
        }
    }

    static boolean stopVinUrl(ServerPlayer player, BlockPos pos) {
        return vinUrl(player, pos, "", -1, false);
    }

    static void stopVinUrl(ServerLevel level, BlockPos pos) {
        for (ServerPlayer player : level.players()) stopVinUrl(player, pos);
    }

    static boolean vinUrlAtCenter() {
        if (noOwo) return true;
        try {
            VinUrlPackets packets = vinUrlPackets();
            return packets.start() != packets.stop();
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return true;
        }
    }

    private record VinUrlPackets(Class<?> start, Class<?> stop) {}

    private static VinUrlPackets vinUrlPackets() throws ClassNotFoundException {
        if (vinUrlPackets == null) {
            try {
                vinUrlPackets = new VinUrlPackets(Class.forName("com.vinurl.net.ClientEvent$PlaySoundRecord"),
                        Class.forName("com.vinurl.net.ClientEvent$StopSoundRecord"));
            } catch (ClassNotFoundException legacy) {
                Class<?> type = Class.forName("com.vinurl.util.Networking$PlaySoundRecord");
                vinUrlPackets = new VinUrlPackets(type, type);
            }
        }
        return vinUrlPackets;
    }

    private static boolean canSend(Object channel, ServerPlayer player) throws ReflectiveOperationException {
        try {
            return (Boolean) channel.getClass().getMethod("canSendToPlayer", ServerPlayer.class).invoke(channel, player);
        } catch (NoSuchMethodException legacyChannel) {
            return true;
        }
    }

    private static Object vinUrlRecord(Class<?> type, BlockPos pos, String url, boolean start, boolean loop)
            throws ReflectiveOperationException {
        try {
            Constructor<?> tagged = start ? type.getConstructor(BlockPos.class, int.class, String.class)
                    : type.getConstructor(BlockPos.class, int.class, String.class, boolean.class);
            return start ? tagged.newInstance(pos, -1, url) : tagged.newInstance(pos, -1, "", false);
        } catch (NoSuchMethodException oldVersion) {
            try {
                return type.getConstructor(BlockPos.class, String.class, boolean.class)
                        .newInstance(pos, start ? url : "", start && loop);
            } catch (NoSuchMethodException oldStop) {
                if (start) throw oldStop;
                return type.getConstructor(BlockPos.class, String.class).newInstance(pos, "");
            }
        }
    }

    static void musicBox(ServerPlayer player, BlockPos pos, String url, int range, float pitch, int offset) {
        if (noMusicBox) return;
        try {
            Class<?> network = Class.forName("com.dannbrown.musicbox.common.init.ModNetwork");
            Object channel = network.getField("CHANNEL").get(null);
            Class<?> type = Class.forName("com.dannbrown.musicbox.common.content.networking.PlayCustomDiscS2CPacket");
            Class<?> packet = Class.forName("com.dannbrown.deltaboxlib.common.registrate.network.NetworkPacket");
            Object payload = type.getConstructor(BlockPos.class, String.class, int.class, float.class)
                    .newInstance(pos, offset < 0 ? "" : url, offset < 0 ? 0 : range, pitch);
            var send = channel.getClass().getMethod("sendToClientPlayer", ServerPlayer.class, packet);
            JukeboxResync.markUrl(player, pos, PlaybackAudience.MUSIC_BOX_SEEK_EVENT, offset);
            send.invoke(channel, player, payload);
        } catch (ReflectiveOperationException | LinkageError failure) {
            noMusicBox = true;
            LOGGER.warn("Could not refresh Music Box audio for a listener", failure);
        }
    }
}
