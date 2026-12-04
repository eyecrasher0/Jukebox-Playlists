package dev.eyecrasher.jukeboxplaylists.bukkit;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Properties;
import org.bukkit.Chunk;
import org.bukkit.block.Block;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Stores the cursor with its chunk. Bukkit 1.12.2 has no persistent data API. */
final class PlaylistPositions {
    private static final String SLOT = "slot";
    private static final String ELAPSED = "elapsed";
    private static final String PENDING = "pending";
    private final Properties legacy = new Properties();
    private final Path legacyFile;
    private final Method container = ServerTasks.optional(Chunk.class, "getPersistentDataContainer");
    private final Constructor<?> key;
    private final Object integer;
    private final Object string;
    private final Method has;
    private final Method get;
    private final Method set;
    private final Method remove;
    private boolean dirty;

    PlaylistPositions(Plugin plugin) throws ReflectiveOperationException, IOException {
        legacyFile = plugin.getDataFolder().toPath().resolve("positions.properties");
        if (container == null) {
            key = null;
            integer = string = null;
            has = get = set = remove = null;
            if (Files.isRegularFile(legacyFile)) {
                try (InputStream input = Files.newInputStream(legacyFile)) { legacy.load(input); }
            }
            return;
        }
        Class<?> namespacedKey = Class.forName("org.bukkit.NamespacedKey");
        key = namespacedKey.getConstructor(String.class, String.class);
        Class<?> type = Class.forName("org.bukkit.persistence.PersistentDataType");
        integer = type.getField("INTEGER").get(null);
        string = type.getField("STRING").get(null);
        has = container.getReturnType().getMethod("has", namespacedKey, type);
        get = container.getReturnType().getMethod("get", namespacedKey, type);
        set = container.getReturnType().getMethod("set", namespacedKey, type, Object.class);
        remove = container.getReturnType().getMethod("remove", namespacedKey);
    }

    int load(Chunk chunk, Block block) {
        return number(chunk, block, SLOT, -1);
    }

    int elapsed(Chunk chunk, Block block, ItemStack record) {
        YamlConfiguration saved = readRecord(readString(chunk, block, ELAPSED), record);
        return saved == null ? 0 : Math.max(0, saved.getInt(ELAPSED));
    }

    void elapsed(Chunk chunk, Block block, ItemStack record, int elapsed) {
        writeRecord(chunk, block, ELAPSED, elapsed > 0 ? record : null, elapsed);
    }

    void clearElapsed(Chunk chunk, Block block) {
        writeString(chunk, block, ELAPSED, null);
    }

    private int number(Chunk chunk, Block block, String property, int absent) {
        if (container != null) {
            Object value = ServerTasks.call(get, ServerTasks.call(container, chunk), key(block, property), integer);
            return value instanceof Integer ? (Integer) value : absent;
        }
        try {
            return Integer.parseInt(legacy.getProperty(legacyKey(block, property), Integer.toString(absent)));
        } catch (NumberFormatException invalid) {
            return absent;
        }
    }

    boolean restorePending(Chunk chunk, Block block, ItemStack current) {
        String saved = readString(chunk, block, PENDING);
        if (saved == null) return false;
        if (readRecord(saved, current) != null) return true;
        pending(chunk, block, null);
        return false;
    }

    private String readString(Chunk chunk, Block block, String property) {
        if (container == null) {
            return legacy.getProperty(legacyKey(block, property));
        }
        Object data = ServerTasks.call(container, chunk);
        Object positionKey = key(block, property);
        return (Boolean) ServerTasks.call(has, data, positionKey, string)
                ? (String) ServerTasks.call(get, data, positionKey, string) : null;
    }

    private static YamlConfiguration readRecord(String saved, ItemStack current) {
        if (saved == null || current == null) return null;
        YamlConfiguration data = new YamlConfiguration();
        try {
            data.loadFromString(saved);
            return current.equals(data.getItemStack("record")) ? data : null;
        } catch (InvalidConfigurationException | IllegalArgumentException invalid) {
            return null;
        }
    }

    void store(Chunk chunk, Block block, int slot) {
        storeNumber(chunk, block, SLOT, slot, -1);
    }

    private void storeNumber(Chunk chunk, Block block, String property, int value, int absent) {
        if (container != null) {
            Object data = ServerTasks.call(container, chunk);
            Object positionKey = key(block, property);
            if (value == absent) ServerTasks.call(remove, data, positionKey);
            else ServerTasks.call(set, data, positionKey, integer, value);
        } else {
            storeLegacy(block, property, value == absent ? null : Integer.toString(value));
        }
    }

    void pending(Chunk chunk, Block block, ItemStack record) {
        writeRecord(chunk, block, PENDING, record, 0);
    }

    private void writeRecord(Chunk chunk, Block block, String property, ItemStack record, int elapsed) {
        String encoded = null;
        if (record != null) {
            YamlConfiguration data = new YamlConfiguration();
            data.set("record", record);
            if (elapsed > 0) data.set(ELAPSED, elapsed);
            encoded = data.saveToString();
        }
        writeString(chunk, block, property, encoded);
    }

    private void writeString(Chunk chunk, Block block, String property, String encoded) {
        if (container == null) {
            storeLegacy(block, property, encoded);
        } else {
            Object data = ServerTasks.call(container, chunk);
            Object positionKey = key(block, property);
            if (encoded == null) ServerTasks.call(remove, data, positionKey);
            else ServerTasks.call(set, data, positionKey, string, encoded);
        }
    }

    void clear(Chunk chunk, Block block) {
        store(chunk, block, -1);
        clearElapsed(chunk, block);
        pending(chunk, block, null);
    }

    private void storeLegacy(Block block, String property, String encoded) {
        String positionKey = legacyKey(block, property);
        Object previous = encoded == null ? legacy.remove(positionKey) : legacy.setProperty(positionKey, encoded);
        if (!Objects.equals(previous, encoded)) dirty = true;
    }

    void saveLegacy() throws IOException {
        if (!dirty) return;
        Files.createDirectories(legacyFile.getParent());
        Path temporary = Files.createTempFile(legacyFile.getParent(), "positions", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) { legacy.store(output, null); }
            try {
                Files.move(temporary, legacyFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, legacyFile, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private Object key(Block block, String property) {
        try {
            return key.newInstance("jukebox_playlists", property + "/" + (block.getX() & 15) + "/" + block.getY() + "/" + (block.getZ() & 15));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot create jukebox position key", failure);
        }
    }

    private static String legacyKey(Block block, String property) {
        String location = block.getWorld().getUID() + "." + block.getX() + "." + block.getY() + "." + block.getZ();
        return SLOT.equals(property) ? location : location + "." + property;
    }
}
