package dev.eyecrasher.jukeboxplaylists;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockJukebox.TileEntityJukebox;
import net.minecraft.init.Blocks;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S28PacketEffect;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

final class Playlists {
    private final Map<TileEntityJukebox, Playback> active = new WeakHashMap<>();
    private final List<TileEntityJukebox> ticking = new ArrayList<>();

    @SuppressWarnings("unchecked")
    void watch(WorldServer world) {
        IWorldAccess listener = (IWorldAccess) Proxy.newProxyInstance(IWorldAccess.class.getClassLoader(),
                new Class<?>[]{IWorldAccess.class}, (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        if ("equals".equals(method.getName())) return proxy == args[0];
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        return "Jukebox Playlists";
                    }
                    if (args == null || args.length != 6 || method.getParameterTypes()[0] != EntityPlayer.class
                            || !Integer.valueOf(1005).equals(args[1]) || (Integer) args[5] <= 0) return null;
                    TileEntity tile = world.getTileEntity((Integer) args[2], (Integer) args[3], (Integer) args[4]);
                    if (!(tile instanceof TileEntityJukebox)) return null;
                    TileEntityJukebox box = (TileEntityJukebox) tile;
                    ItemStack current = box.func_145856_a();
                    if (empty(current) || chest(world, box.xCoord, box.yCoord + 1, box.zCoord) == null) return null;
                    Playback playback = active.computeIfAbsent(box, key -> new Playback(world, key, false));
                    playback.cuedRecord = current;
                    playback.initiallyCued = PlaybackAudience.recipients((List<EntityPlayer>) world.playerEntities,
                            player -> player != args[0] && player instanceof EntityPlayerMP
                                    && player.getDistanceSq(box.xCoord, box.yCoord, box.zCoord)
                                            < PlaybackAudience.HEARING_DISTANCE_SQUARED);
                    return null;
                });
        world.addWorldAccess(listener);
    }

    void unload(WorldServer world) {
        active.keySet().removeIf(box -> box.getWorldObj() == world);
    }

    void load(Chunk chunk) {
        if (!(chunk.worldObj instanceof WorldServer)) return;
        WorldServer world = (WorldServer) chunk.worldObj;
        for (Object tile : chunk.chunkTileEntityMap.values()) {
            if (!(tile instanceof TileEntityJukebox)) continue;
            TileEntityJukebox box = (TileEntityJukebox) tile;
            if (!empty(box.func_145856_a())) active.computeIfAbsent(box, key -> new Playback(world, key, true));
        }
    }

    void tick(WorldServer world) {
        // Changes to a jukebox can notify neighbors, which may change the world's tile list.
        for (Object tile : world.loadedTileEntityList) {
            if (tile instanceof TileEntityJukebox) ticking.add((TileEntityJukebox) tile);
        }
        try {
            for (TileEntityJukebox box : ticking) {
                if (box.isInvalid() || !world.blockExists(box.xCoord, box.yCoord, box.zCoord)) continue;
                if (world.getBlock(box.xCoord, box.yCoord, box.zCoord) != Blocks.jukebox) continue;
                IInventory chest = chest(world, box.xCoord, box.yCoord + 1, box.zCoord);
                if (chest == null) {
                    Playback playback = active.get(box);
                    if (playback != null && !playback.resume) {
                        ItemStack current = box.func_145856_a();
                        if (!empty(current) && current.getItem() instanceof ItemRecord && playback.audience.tracks(current)) {
                            long length = length((ItemRecord) current.getItem());
                            if (length <= 0 || playback.elapsed < length + 20) {
                                playback.audience.release(current);
                                PlaylistPositions.elapsed(world, box, ++playback.elapsed);
                                continue;
                            }
                        }
                        playback.syncPlayback(world, box, null);
                        active.remove(box);
                    }
                    continue;
                }
                active.computeIfAbsent(box, key -> new Playback(world, key, false)).tick(world, box, chest);
            }
        } finally {
            ticking.clear();
        }
    }

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private static IInventory chest(WorldServer world, int x, int y, int z) {
        if (y >= world.getHeight()) return null;
        Block block = world.getBlock(x, y, z);
        if (block != Blocks.chest && block != Blocks.trapped_chest) return null;
        for (int[] side : SIDES) {
            int adjacentX = x + side[0], adjacentZ = z + side[1];
            if (!world.blockExists(adjacentX, y, adjacentZ) || world.getBlock(adjacentX, y, adjacentZ) == block) return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof IInventory ? (IInventory) tile : null;
    }

    private static final class Playback {
        private static final int REPEATING = -2;
        private ItemStack previous;
        private long elapsed;
        private final PlaybackAudience<EntityPlayer> audience = new PlaybackAudience<>();
        private ItemStack cuedRecord;
        private Set<EntityPlayer> initiallyCued;
        private boolean resume;

        private int position;

        Playback(WorldServer world, TileEntityJukebox box, boolean loaded) {
            position = PlaylistPositions.get(world, box);
            previous = box.func_145856_a();
            elapsed = loaded ? PlaylistPositions.elapsed(world, box) : 0;
            resume = loaded && !empty(previous);
        }

        void tick(WorldServer world, TileEntityJukebox box, IInventory chest) {
            ItemStack current = box.func_145856_a();
            if (current != previous) {
                previous = current;
                elapsed = 0;
                resume = false;
            }
            syncPlayback(world, box, current);
            if (empty(current)) {
                PlaylistPositions.elapsed(world, box, 0);
                advance(world, box, chest, null);
            } else if (current.getItem() instanceof ItemRecord) {
                long length = length((ItemRecord) current.getItem());
                PlaylistPositions.elapsed(world, box, ++elapsed);
                if (elapsed >= length + 20 && length > 0) advance(world, box, chest, current);
            }
            resume = false;
        }

        @SuppressWarnings("unchecked")
        private void syncPlayback(WorldServer world, TileEntityJukebox box, ItemStack record) {
            int sound = empty(record) || !(record.getItem() instanceof ItemRecord)
                    ? 0 : Item.getIdFromItem(record.getItem());
            Set<EntityPlayer> cued = !resume && record == cuedRecord ? initiallyCued : null;
            cuedRecord = null;
            initiallyCued = null;
            audience.update(world.getTotalWorldTime(), sound == 0 ? null : record, elapsed, cued == null ? null : cued::contains,
                    () -> (List<EntityPlayer>) world.playerEntities,
                    player -> player instanceof EntityPlayerMP && player.getDistanceSq(box.xCoord, box.yCoord, box.zCoord)
                            < PlaybackAudience.HEARING_DISTANCE_SQUARED,
                    (player, offset) -> {
                        send((EntityPlayerMP) player, box.xCoord, box.yCoord, box.zCoord, PlaybackAudience.SEEK_EVENT, offset);
                        send((EntityPlayerMP) player, box.xCoord, box.yCoord, box.zCoord, 1005, sound);
                    },
                    player -> {
                        if (world.playerEntities.contains(player)) send((EntityPlayerMP) player, box.xCoord, box.yCoord, box.zCoord, 1005, 0);
                    });
        }

        private void advance(WorldServer world, TileEntityJukebox box, IInventory chest, ItemStack current) {
            boolean canReturn = current == null
                    || current.stackSize <= Math.min(current.getMaxStackSize(), chest.getInventoryStackLimit());
            int size = chest.getSizeInventory();
            int cursor = position < -1 || position >= size ? -1 : position;
            for (int offset = 1; canReturn && offset <= size; offset++) {
                int slot = (cursor + offset) % size;
                ItemStack next = chest.getStackInSlot(slot);
                if (empty(next) || !(next.getItem() instanceof ItemRecord)
                        || next.stackSize > next.getMaxStackSize()) continue;
                play(world, box, next.copy());
                chest.setInventorySlotContents(slot, current);
                setPosition(world, box, slot);
                chest.markDirty();
                return;
            }
            if (canReturn) setPosition(world, box, current == null ? -1 : REPEATING);
            if (current != null) play(world, box, current);
        }

        private void setPosition(WorldServer world, TileEntityJukebox box, int slot) {
            if (position == slot) return;
            position = slot;
            PlaylistPositions.store(world, box, slot);
        }

        private void play(WorldServer world, TileEntityJukebox box, ItemStack record) {
            box.func_145857_a(record);
            world.setBlockMetadataWithNotify(box.xCoord, box.yCoord, box.zCoord, 1, 3);
            world.func_147453_f(box.xCoord, box.yCoord, box.zCoord, Blocks.jukebox);
            sound(world, box, record);
            previous = box.func_145856_a();
            elapsed = 0;
            PlaylistPositions.elapsed(world, box, 0);
            box.markDirty();
        }
    }

    private static boolean empty(ItemStack item) { return item == null || item.stackSize <= 0; }

    private static long length(ItemRecord record) {
        String defaultSound = "records." + record.recordName;
        ResourceLocation sound = record.getRecordResource(defaultSound);
        if (sound == null) sound = new ResourceLocation(defaultSound);
        return LegacyDiscLengths.ticks(sound.toString(), record.getUnlocalizedName());
    }

    private static void send(EntityPlayerMP player, int x, int y, int z, int event, int data) {
        player.playerNetServerHandler.sendPacket(new S28PacketEffect(event, x, y, z, data, false));
    }

    private static void sound(WorldServer world, TileEntityJukebox box, ItemStack record) {
        world.playAuxSFX(1005, box.xCoord, box.yCoord, box.zCoord, Item.getIdFromItem(record.getItem()));
    }
}
