package dev.eyecrasher.jukeboxplaylists;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.block.Block;
import net.minecraft.block.BlockJukebox;
import net.minecraft.block.BlockJukebox.TileEntityJukebox;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketEffect;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityLockable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import java.lang.reflect.Field;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

final class Playlists {
    private static final String CURSOR = "jukebox_playlists:position";
    private static final String ELAPSED = "jukebox_playlists:elapsed";
    private static final String ADVANCE_PENDING = "jukebox_playlists:advance_pending";
    private final Map<TileEntityJukebox, Playback> active = new WeakHashMap<>();
    private final List<TileEntityJukebox> ticking = new ArrayList<>();

    void watch(WorldServer world) {
        IWorldEventListener listener = (IWorldEventListener) Proxy.newProxyInstance(IWorldEventListener.class.getClassLoader(),
                new Class<?>[]{IWorldEventListener.class}, (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        if ("equals".equals(method.getName())) return proxy == args[0];
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        return "Jukebox Playlists";
                    }
                    if (args == null || args.length != 4 || method.getParameterTypes()[0] != EntityPlayer.class
                            || !Integer.valueOf(1010).equals(args[1]) || (Integer) args[3] <= 0) return null;
                    BlockPos pos = (BlockPos) args[2];
                    TileEntity tile = world.getTileEntity(pos);
                    if (!(tile instanceof TileEntityJukebox)) return null;
                    TileEntityJukebox box = (TileEntityJukebox) tile;
                    ItemStack current = box.getRecord();
                    if (empty(current) || chest(world, pos.up()) == null) return null;
                    Playback playback = active.computeIfAbsent(box, key -> new Playback(key, false));
                    playback.cuedRecord = current;
                    playback.initiallyCued = PlaybackAudience.recipients(world.playerEntities,
                            player -> player != args[0] && player instanceof EntityPlayerMP
                                    && player.getDistanceSq(pos.getX(), pos.getY(), pos.getZ())
                                            < PlaybackAudience.HEARING_DISTANCE_SQUARED);
                    return null;
                });
        world.addEventListener(listener);
    }

    void unload(WorldServer world) {
        active.keySet().removeIf(box -> box.getWorld() == world);
    }

    void load(Chunk chunk) {
        for (TileEntity tile : chunk.getTileEntityMap().values()) {
            if (!(tile instanceof TileEntityJukebox)) continue;
            TileEntityJukebox box = (TileEntityJukebox) tile;
            if (!empty(box.getRecord()) || box.getTileData().hasKey(ADVANCE_PENDING)) {
                active.computeIfAbsent(box, key -> new Playback(key, true));
            }
        }
    }

    void save(Chunk chunk, NBTTagCompound data) {
        NBTTagList tiles = data.getCompoundTag("Level").getTagList("TileEntities", 10);
        for (int i = 0; i < tiles.tagCount(); i++) {
            NBTTagCompound tile = tiles.getCompoundTagAt(i);
            NBTTagCompound forgeData = tile.getCompoundTag("ForgeData");
            BlockPos pos = new BlockPos(tile.getInteger("x"), tile.getInteger("y"), tile.getInteger("z"));
            TileEntity live = chunk.getTileEntityMap().get(pos);
            if (!(live instanceof TileEntityJukebox)) continue;
            Playback playback = active.get(live);
            NBTTagCompound saved = forgeData.copy();
            if (playback == null || !playback.pendingFor((TileEntityJukebox) live)) {
                saved.removeTag(ADVANCE_PENDING);
            }
            if (playback != null && playback.previous == ((TileEntityJukebox) live).getRecord()
                    && !empty(playback.previous) && playback.elapsed > 0) {
                saved.setLong(ELAPSED, playback.elapsed);
            } else saved.removeTag(ELAPSED);
            if (!saved.hasNoTags()) tile.setTag("ForgeData", saved);
            else tile.removeTag("ForgeData");
        }
    }

    void tick(WorldServer world) {
        // Changes to a jukebox can notify neighbors, which may change the world's tile list.
        for (TileEntity tile : world.loadedTileEntityList) {
            if (tile instanceof TileEntityJukebox) ticking.add((TileEntityJukebox) tile);
        }
        try {
            for (TileEntityJukebox box : ticking) {
                if (box.isInvalid() || !world.isBlockLoaded(box.getPos())) continue;
                IBlockState state = world.getBlockState(box.getPos());
                if (state.getBlock() != Blocks.JUKEBOX) continue;
                IInventory chest = chest(world, box.getPos().up());
                if (chest == null && !active.containsKey(box) && !box.getTileData().hasKey(ADVANCE_PENDING)) continue;
                boolean canAdvance = chest != null
                        && (!(chest instanceof TileEntityLockable) || !((TileEntityLockable) chest).isLocked());
                active.computeIfAbsent(box, key -> new Playback(key, false)).tick(world, box, chest, canAdvance);
            }
        } finally {
            ticking.clear();
        }
    }

    private static IInventory chest(WorldServer world, BlockPos pos) {
        if (pos.getY() >= world.getHeight()) return null;
        Block block = world.getBlockState(pos).getBlock();
        if (block != Blocks.CHEST && block != Blocks.TRAPPED_CHEST) return null;
        for (EnumFacing face : EnumFacing.Plane.HORIZONTAL) {
            BlockPos adjacent = pos.offset(face);
            if (!world.isBlockLoaded(adjacent) || world.getBlockState(adjacent).getBlock() == block) return null;
        }
        TileEntity tile = world.getTileEntity(pos);
        return tile instanceof IInventory ? (IInventory) tile : null;
    }

    private static final class Playback {
        private ItemStack previous;
        private long elapsed;
        private final PlaybackAudience<EntityPlayer> audience = new PlaybackAudience<>();
        private ItemStack cuedRecord;
        private Set<EntityPlayer> initiallyCued;
        private boolean resume;
        private boolean pending;

        Playback(TileEntityJukebox box, boolean loaded) {
            previous = box.getRecord();
            pending = box.getTileData().hasKey(ADVANCE_PENDING);
            if (pending && (!loaded || !matchesPending(box, previous))) setPending(box, null);
            elapsed = loaded ? Math.max(0, box.getTileData().getLong(ELAPSED)) : 0;
            resume = loaded && !pending && !empty(previous);
        }

        void tick(WorldServer world, TileEntityJukebox box, IInventory chest, boolean canAdvance) {
            ItemStack current = box.getRecord();
            if (current != previous || pending && !matchesPending(box, current)) {
                previous = current;
                elapsed = 0;
                resume = false;
                setPending(box, null);
            }
            if (chest != null || pending || empty(current) || !(current.getItem() instanceof ItemRecord)
                    || !audience.release(current)) {
                syncPlayback(world, box, chest == null || pending ? null : current);
            }
            if (empty(current)) {
                setPending(box, null);
                if (canAdvance) advance(world, box, chest, null);
            } else if (current.getItem() instanceof ItemRecord) {
                if (resume && chest == null) return;
                long length = length((ItemRecord) current.getItem());
                if (!pending && chest != null) world.getChunkFromBlockCoords(box.getPos()).markDirty();
                if (pending || (++elapsed >= length + 20 && length > 0)) {
                    setPending(box, canAdvance ? null : current);
                    if (canAdvance) advance(world, box, chest, current);
                }
            } else {
                setPending(box, null);
            }
            resume = false;
        }

        private boolean pendingFor(TileEntityJukebox box) {
            ItemStack current = box.getRecord();
            return pending && previous == current && matchesPending(box, current);
        }

        private static boolean matchesPending(TileEntityJukebox box, ItemStack record) {
            return !empty(record) && record.writeToNBT(new NBTTagCompound()).equals(box.getTileData().getTag(ADVANCE_PENDING));
        }

        private void setPending(TileEntityJukebox box, ItemStack record) {
            if (pending == (record != null)) return;
            pending = record != null;
            if (pending) box.getTileData().setTag(ADVANCE_PENDING, record.writeToNBT(new NBTTagCompound()).copy());
            else box.getTileData().removeTag(ADVANCE_PENDING);
            box.markDirty();
        }

        private void syncPlayback(WorldServer world, TileEntityJukebox box, ItemStack record) {
            BlockPos pos = box.getPos();
            int sound = empty(record) || !(record.getItem() instanceof ItemRecord)
                    ? 0 : Item.getIdFromItem(record.getItem());
            Set<EntityPlayer> cued = !resume && record == cuedRecord ? initiallyCued : null;
            cuedRecord = null;
            initiallyCued = null;
            audience.update(world.getTotalWorldTime(), sound == 0 ? null : record, elapsed, cued == null ? null : cued::contains,
                    () -> world.playerEntities,
                    player -> player instanceof EntityPlayerMP && player.getDistanceSq(pos.getX(), pos.getY(), pos.getZ())
                            < PlaybackAudience.HEARING_DISTANCE_SQUARED,
                    (player, offset) -> {
                        send((EntityPlayerMP) player, pos, PlaybackAudience.SEEK_EVENT, offset);
                        send((EntityPlayerMP) player, pos, 1010, sound);
                    },
                    player -> {
                        if (world.playerEntities.contains(player)) send((EntityPlayerMP) player, pos, 1010, 0);
                    });
        }

        private void advance(WorldServer world, TileEntityJukebox box, IInventory chest, ItemStack current) {
            boolean canReturn = current == null
                    || current.getCount() <= Math.min(current.getMaxStackSize(), chest.getInventoryStackLimit());
            int size = chest.getSizeInventory();
            int cursor = box.getTileData().hasKey(CURSOR) ? box.getTileData().getInteger(CURSOR) : -1;
            if (cursor < -1 || cursor >= size) cursor = -1;
            for (int offset = 1; canReturn && offset <= size; offset++) {
                int slot = (cursor + offset) % size;
                ItemStack next = chest.getStackInSlot(slot);
                if (empty(next) || !(next.getItem() instanceof ItemRecord)
                        || next.getCount() > next.getMaxStackSize()) continue;
                play(world, box, next.copy());
                chest.setInventorySlotContents(slot, current == null ? ItemStack.EMPTY : current);
                box.getTileData().setInteger(CURSOR, slot);
                box.markDirty();
                chest.markDirty();
                return;
            }
            if (current != null) {
                if (canReturn) box.getTileData().setInteger(CURSOR, -1);
                play(world, box, current);
            } else if (box.getTileData().hasKey(CURSOR)) {
                box.getTileData().removeTag(CURSOR);
                box.markDirty();
            }
        }

        private void play(WorldServer world, TileEntityJukebox box, ItemStack record) {
            BlockPos pos = box.getPos();
            IBlockState state = world.getBlockState(pos);
            box.setRecord(record);
            world.setBlockState(pos, state.withProperty(BlockJukebox.HAS_RECORD, true), 3);
            world.updateComparatorOutputLevel(pos, state.getBlock());
            sound(world, box, record);
            previous = box.getRecord();
            elapsed = 0;
            box.markDirty();
        }
    }

    private static boolean empty(ItemStack item) { return item == null || item.isEmpty(); }

    private static final Field RECORD_SOUND = soundField(ItemRecord.class, SoundEvent.class);
    private static final Field SOUND_NAME = soundField(SoundEvent.class, ResourceLocation.class);

    private static Field soundField(Class<?> owner, Class<?> type) {
        // The accessors are stripped on a dedicated server, but the values are saved by the constructors.
        for (Field field : owner.getDeclaredFields()) {
            if (field.getType() == type) {
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }

    private static long length(ItemRecord record) {
        if (RECORD_SOUND == null || SOUND_NAME == null) return -1;
        try {
            Object sound = RECORD_SOUND.get(record);
            ResourceLocation name = sound == null ? null : (ResourceLocation) SOUND_NAME.get(sound);
            return LegacyDiscLengths.ticks(name == null ? null : name.toString(), record.getUnlocalizedName());
        } catch (IllegalAccessException failure) {
            return -1;
        }
    }

    private static void send(EntityPlayerMP player, BlockPos pos, int event, int data) {
        player.connection.sendPacket(new SPacketEffect(event, pos, data, false));
    }

    private static void sound(WorldServer world, TileEntityJukebox box, ItemStack record) {
        world.playEvent(1010, box.getPos(), Item.getIdFromItem(record.getItem()));
    }
}
