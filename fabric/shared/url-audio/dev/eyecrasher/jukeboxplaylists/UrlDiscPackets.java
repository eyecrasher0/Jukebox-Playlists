package dev.eyecrasher.jukeboxplaylists;

import java.lang.reflect.Constructor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Optional point-to-point adapters for the disc mods' native audio messages. */
final class UrlDiscPackets {
    private static final Logger LOGGER = LoggerFactory.getLogger("jukebox-playlists");
    private static boolean noOwo;
    private static boolean noMusicBox;

    private UrlDiscPackets() {}

    static boolean vinUrl(ServerPlayer player, BlockPos pos, String url, boolean start) {
        if (noOwo) return false;
        try {
            Object channel = Class.forName("com.vinurl.util.Constants").getField("NETWORK_CHANNEL").get(null);
            if (!canSend(channel, player)) return true;
            Object recipient = channel.getClass().getMethod("serverHandle", Player.class).invoke(channel, player);
            Class<?> type = Class.forName("com.vinurl.net.ClientEvent$" + (start ? "PlaySoundRecord" : "StopSoundRecord"));
            Object payload = vinUrlRecord(type, pos, url, start);
            recipient.getClass().getMethod("send", Record.class).invoke(recipient, payload);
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

    private static boolean canSend(Object channel, ServerPlayer player) throws ReflectiveOperationException {
        try {
            return (Boolean) channel.getClass().getMethod("canSendToPlayer", ServerPlayer.class).invoke(channel, player);
        } catch (NoSuchMethodException legacyChannel) {
            return true;
        }
    }

    private static Object vinUrlRecord(Class<?> type, BlockPos pos, String url, boolean start)
            throws ReflectiveOperationException {
        try {
            Constructor<?> tagged = start ? type.getConstructor(BlockPos.class, int.class, String.class)
                    : type.getConstructor(BlockPos.class, int.class, String.class, boolean.class);
            return start ? tagged.newInstance(pos, -1, url) : tagged.newInstance(pos, -1, url, true);
        } catch (NoSuchMethodException oldVersion) {
            return type.getConstructor(BlockPos.class, String.class, boolean.class).newInstance(pos, url, !start);
        }
    }

    static void musicBox(ServerPlayer player, BlockPos pos, String url, int range, float pitch) {
        if (noMusicBox) return;
        try {
            Class<?> network = Class.forName("com.dannbrown.musicbox.common.init.ModNetwork");
            Object channel = network.getField("CHANNEL").get(null);
            Class<?> type = Class.forName("com.dannbrown.musicbox.common.content.networking.PlayCustomDiscS2CPacket");
            Class<?> packet = Class.forName("com.dannbrown.deltaboxlib.common.registrate.network.NetworkPacket");
            Object payload = type.getConstructor(BlockPos.class, String.class, int.class, float.class)
                    .newInstance(pos, url, range, pitch);
            channel.getClass().getMethod("sendToClientPlayer", ServerPlayer.class, packet).invoke(channel, player, payload);
        } catch (ReflectiveOperationException | LinkageError failure) {
            noMusicBox = true;
            LOGGER.warn("Could not refresh Music Box audio for a listener", failure);
        }
    }
}
