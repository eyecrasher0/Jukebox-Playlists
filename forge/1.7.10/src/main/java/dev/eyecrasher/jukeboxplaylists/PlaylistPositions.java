package dev.eyecrasher.jukeboxplaylists;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

/** Forge 1.7.10 predates persistent custom data on tile entities. */
public final class PlaylistPositions extends WorldSavedData {
    private static final String NAME = "jukebox_playlists";
    private NBTTagCompound slots = new NBTTagCompound();
    private NBTTagCompound playback = new NBTTagCompound();

    public PlaylistPositions(String name) { super(name); }

    @Override public void readFromNBT(NBTTagCompound data) {
        slots = data.getCompoundTag("slots");
        playback = data.getCompoundTag("playback");
    }

    @Override public void writeToNBT(NBTTagCompound data) {
        data.setTag("slots", slots);
        data.setTag("playback", playback);
    }

    static int get(WorldServer world, TileEntity box) {
        PlaylistPositions state = (PlaylistPositions) world.perWorldStorage.loadData(PlaylistPositions.class, NAME);
        String key = key(box.xCoord, box.yCoord, box.zCoord);
        return state != null && state.slots.hasKey(key) ? state.slots.getInteger(key) : -1;
    }

    static long elapsed(WorldServer world, TileEntity box) {
        PlaylistPositions state = state(world, false);
        return state == null ? 0 : state.playback.getLong(key(box.xCoord, box.yCoord, box.zCoord));
    }

    static void elapsed(WorldServer world, TileEntity box, long time) {
        PlaylistPositions state = state(world, time > 0);
        if (state == null) return;
        String where = key(box.xCoord, box.yCoord, box.zCoord);
        if (time == 0) {
            if (!state.playback.hasKey(where)) return;
            state.playback.removeTag(where);
        } else {
            state.playback.setLong(where, time);
        }
        state.markDirty();
    }

    static void store(WorldServer world, TileEntity box, int slot) {
        if (!box.isInvalid()) store(world, key(box.xCoord, box.yCoord, box.zCoord), slot);
    }

    public static void removed(World world, int x, int y, int z) {
        if (!(world instanceof WorldServer)) return;
        String where = key(x, y, z);
        WorldServer server = (WorldServer) world;
        store(server, where, -1);
        PlaylistPositions state = state(server, false);
        if (state != null && state.playback.hasKey(where)) {
            state.playback.removeTag(where);
            state.markDirty();
        }
    }

    private static PlaylistPositions state(WorldServer world, boolean create) {
        PlaylistPositions state = (PlaylistPositions) world.perWorldStorage.loadData(PlaylistPositions.class, NAME);
        if (state == null && create) {
            state = new PlaylistPositions(NAME);
            world.perWorldStorage.setData(NAME, state);
        }
        return state;
    }

    private static void store(WorldServer world, String key, int slot) {
        PlaylistPositions state = state(world, slot != -1);
        if (state == null) return;
        if (slot == -1) {
            if (!state.slots.hasKey(key)) return;
            state.slots.removeTag(key);
        } else {
            state.slots.setInteger(key, slot);
        }
        state.markDirty();
    }

    private static String key(int x, int y, int z) { return x + "," + y + "," + z; }
}
