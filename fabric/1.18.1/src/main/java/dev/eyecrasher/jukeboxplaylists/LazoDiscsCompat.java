package dev.eyecrasher.jukeboxplaylists;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Optional bridge to LazoDiscs. */
public final class LazoDiscsCompat {
    private static final Api API = findApi();
    private static final ThreadLocal<PlaylistJukebox> SILENT_RESTORE = new ThreadLocal<>();

    private LazoDiscsCompat() {}

    public static boolean isCustom(ItemStack stack) {
        return API != null && !stack.isEmpty() && (Boolean) invoke(API.hasCustomDisc, null, stack);
    }

    public static boolean canAutoPlay(ItemStack stack) {
        return !isCustom(stack) || allowedWithoutPlayer();
    }

    private static boolean allowedWithoutPlayer() {
        return API.canPlay != null && (Boolean) invoke(API.canPlay, null, (Object) null);
    }

    public static boolean restoringSilently(Level level, BlockPos pos) {
        BlockEntity entity = (BlockEntity) SILENT_RESTORE.get();
        return entity != null && entity.getLevel() == level && entity.getBlockPos().equals(pos);
    }

    public static boolean play(PlaylistJukebox box, ItemStack stack) {
        if (!isCustom(stack)) return false;
        BlockEntity entity = (BlockEntity) box;
        if (!allowedWithoutPlayer()) {
            // A failed swap can restore the original stack without replaying it.
            PlaylistJukebox previous = SILENT_RESTORE.get();
            SILENT_RESTORE.set(box);
            try {
                invoke(API.setDisc, entity, stack);
            } finally {
                if (previous == null) SILENT_RESTORE.remove();
                else SILENT_RESTORE.set(previous);
            }
            return true;
        }
        // LazoDiscs' setter suppresses the underlying vanilla song. Older
        // setters also notify its playback manager themselves.
        invoke(API.setDisc, entity, stack);
        if (!API.setterStartsPlayback) {
            invoke(API.itemChanged, invoke(API.playback, null),
                    entity.getLevel(), entity.getBlockPos(), stack, "jukebox-playlists");
        }
        return true;
    }

    public static void finishedRetained(Level level, BlockPos pos, Object source) {
        Object entry = activeEntry(level, pos);
        if (entry != null && invoke(API.entrySource, entry) == source) finished(level, pos, entry);
    }

    public static void finished(Level level, BlockPos pos, Object entry) {
        // The LazoDiscs callback is dispatched to the Minecraft server thread.
        // Recheck the world: removal/chunk unload must never consume a record.
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof PlaylistJukebox) {
            PlaylistJukebox box = (PlaylistJukebox) entity;
            if (isCustom(box.playlist$current())) box.playlist$customFinished(entry);
        }
    }

    public static boolean playing(PlaylistJukebox box, Object finishedEntry) {
        BlockEntity entity = (BlockEntity) box;
        Object entry = activeEntry(entity.getLevel(), entity.getBlockPos());
        return entry != null && entry != finishedEntry;
    }

    private static Object activeEntry(Level level, BlockPos pos) {
        try {
            Object key = API.sourceKey.newInstance(level.dimension(), pos);
            return ((Map<?, ?>) API.active.get(invoke(API.playback, null))).get(key);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot read LazoDiscs playback", failure);
        }
    }

    private static Api findApi() {
        ClassLoader loader = LazoDiscsCompat.class.getClassLoader();
        try {
            Class<?> data = Class.forName("com.eyecrasher.lazodiscs.data.DiscDataUtil", false, loader);
            Class<?> access = Class.forName("com.eyecrasher.lazodiscs.access.LazoDiscJukeboxAccess", false, loader);
            Class<?> mod = Class.forName("com.eyecrasher.lazodiscs.LazoDiscs", false, loader);
            Method playback = mod.getMethod("playback");
            Class<?> source = Class.forName("com.eyecrasher.lazodiscs.server.SourceKey", false, loader);
            Constructor<?> sourceKey = source.getConstructor(net.minecraft.resources.ResourceKey.class, BlockPos.class);
            Field active = playback.getReturnType().getDeclaredField("active");
            active.setAccessible(true);
            Class<?> entry = Class.forName("com.eyecrasher.lazodiscs.server.ActiveJukeboxSource", false, loader);
            Method changed = null;
            for (Method method : playback.getReturnType().getMethods()) {
                if (method.getName().equals("onJukeboxItemChanged") && method.getParameterTypes().length == 4) changed = method;
            }
            if (changed == null) throw new NoSuchMethodException("onJukeboxItemChanged");
            return new Api(data.getMethod("hasCustomDisc", ItemStack.class),
                    access.getMethod("lazodiscs$setLazoDiscItem", ItemStack.class),
                    playback, changed, sourceKey, active, findPermissionCheck(loader),
                    entry.getMethod("source"), Platform.lazoSetterStartsPlayback());
        } catch (ClassNotFoundException absent) {
            return null;
        } catch (ReflectiveOperationException incompatible) {
            throw new IllegalStateException("Jukebox Playlists does not recognize the installed LazoDiscs playback API", incompatible);
        }
    }

    private static Method findPermissionCheck(ClassLoader loader) {
        try {
            Class<?> permissions = Class.forName("com.eyecrasher.lazodiscs.server.LazoDiscsPermissions", false, loader);
            return permissions.getMethod("canPlay", Player.class);
        } catch (ClassNotFoundException | NoSuchMethodException unavailable) {
            return null;
        }
    }

    private static Object invoke(Method method, Object receiver, Object... args) {
        try {
            return method.invoke(receiver, args);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("LazoDiscs playlist integration failed: " + method.getName(), failure);
        }
    }

    private static final class Api {
        final Method hasCustomDisc, setDisc, playback, itemChanged, canPlay, entrySource;
        final Constructor<?> sourceKey;
        final Field active;
        final boolean setterStartsPlayback;

        Api(Method hasCustomDisc, Method setDisc, Method playback, Method itemChanged,
            Constructor<?> sourceKey, Field active, Method canPlay, Method entrySource,
            boolean setterStartsPlayback) {
            this.hasCustomDisc = hasCustomDisc;
            this.setDisc = setDisc;
            this.playback = playback;
            this.itemChanged = itemChanged;
            this.sourceKey = sourceKey;
            this.active = active;
            this.canPlay = canPlay;
            this.entrySource = entrySource;
            this.setterStartsPlayback = setterStartsPlayback;
        }
    }
}
