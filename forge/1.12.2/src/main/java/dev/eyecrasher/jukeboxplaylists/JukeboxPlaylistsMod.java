package dev.eyecrasher.jukeboxplaylists;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

@Mod(modid = "jukebox_playlists", name = "Jukebox Playlists", version = "1.1.3",
        acceptedMinecraftVersions = "[1.12.2]", acceptableRemoteVersions = "*")
public final class JukeboxPlaylistsMod {
    private final Playlists playlists = new Playlists();

    @Mod.EventHandler
    public void initialize(FMLPreInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void worldLoaded(WorldEvent.Load event) {
        if (event.getWorld() instanceof WorldServer) playlists.watch((WorldServer) event.getWorld());
    }

    @SubscribeEvent
    public void worldUnloaded(WorldEvent.Unload event) {
        if (event.getWorld() instanceof WorldServer) playlists.unload((WorldServer) event.getWorld());
    }

    @SubscribeEvent
    public void chunkLoaded(ChunkEvent.Load event) {
        if (event.getWorld() instanceof WorldServer) playlists.load(event.getChunk());
    }

    @SubscribeEvent
    public void chunkSaved(ChunkDataEvent.Save event) {
        if (event.getWorld() instanceof WorldServer) playlists.save(event.getChunk(), event.getData());
    }

    @SubscribeEvent
    public void tick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.world instanceof WorldServer)) return;
        WorldServer world = (WorldServer) event.world;
        MinecraftServer server = world.getMinecraftServer();
        // The integrated host must receive the first record's one-shot sound.
        if (!server.isDedicatedServer() && server.getCurrentPlayerCount() == 0) return;
        playlists.tick(world);
    }
}
