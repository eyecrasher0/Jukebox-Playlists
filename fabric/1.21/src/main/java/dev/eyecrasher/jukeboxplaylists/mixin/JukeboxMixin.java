package dev.eyecrasher.jukeboxplaylists.mixin;

import dev.eyecrasher.jukeboxplaylists.JukeboxResync;
import dev.eyecrasher.jukeboxplaylists.PlaylistJukebox;
import net.minecraft.server.level.ServerLevel;
import dev.eyecrasher.jukeboxplaylists.Playlists;
import dev.eyecrasher.jukeboxplaylists.Platform;
import dev.eyecrasher.jukeboxplaylists.LazoDiscsCompat;
import dev.eyecrasher.jukeboxplaylists.UrlDiscCompat;
import dev.eyecrasher.jukeboxplaylists.UrlSongPlayer;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(JukeboxBlockEntity.class)
public abstract class JukeboxMixin implements PlaylistJukebox {
    @Unique private JukeboxResync playlist$resync;
    @Unique private boolean playlist$restored;
    @Unique private ItemStack playlist$urlRecord = ItemStack.EMPTY;
    @Unique private int playlist$cursor = -1;
    @Unique private int playlist$advanceDelay = -1;
    @Unique private ItemStack playlist$finishedItem = ItemStack.EMPTY;
    @Unique private int playlist$finishedCount;


    @Override public int playlist$position() { return playlist$cursor; }
    @Override public void playlist$position(int position) { playlist$cursor = position; }
    @Override public ItemStack playlist$current() {
        return ((JukeboxBlockEntity) (Object) this).getTheItem();
    }

    @Override public void playlist$play(ItemStack stack) {
        JukeboxBlockEntity jukebox = (JukeboxBlockEntity) (Object) this;
        playlist$markFinished(ItemStack.EMPTY, -1);
        if (LazoDiscsCompat.play(this, stack)) return;
        jukebox.setTheItem(stack);
    }

    @Override public void playlist$tick() {
        JukeboxBlockEntity jukebox = (JukeboxBlockEntity) (Object) this;
        Level level = jukebox.getLevel();
        if (level == null || Platform.isClient(level) || jukebox.isRemoved()) return;
        ItemStack current = playlist$current();
        if (playlist$advanceDelay >= 0 && !playlist$hasCompletion(current)) {
            playlist$markFinished(ItemStack.EMPTY, -1);
        }
        boolean custom = LazoDiscsCompat.isCustom(current);
        if (custom) {
            // Keep vanilla's one-second gap, including for unavailable URLs;
            // never start a tight retry loop on the audio loader thread.
            if (playlist$advanceDelay > 0) playlist$advanceDelay--;
            if (playlist$advanceDelay == 0 && LazoDiscsCompat.playing(this)) {
                playlist$markFinished(ItemStack.EMPTY, -1);
            }
        } else if (!playlist$tickUrlDisc(jukebox, level, current)) {
            boolean wasPlaying = jukebox.getSongPlayer().isPlaying();
            JukeboxBlockEntity.tick(level, jukebox.getBlockPos(), jukebox.getBlockState(), jukebox);
            if (jukebox.getSongPlayer().isPlaying()) {
                if (playlist$advanceDelay >= 0) {
                    playlist$markFinished(ItemStack.EMPTY, -1);
                }
            } else if (wasPlaying && !current.isEmpty() && current == playlist$current()) {
                playlist$markFinished(current, 0);
            }
        }
        playlist$syncPlayback(jukebox, (ServerLevel) level, current, custom);
        if (playlist$current().isEmpty()) {
            Playlists.advance(this, false);
        } else if (playlist$advanceDelay == 0 && playlist$hasCompletion(playlist$current())
                && Playlists.advance(this, true) && playlist$advanceDelay == 0) {
            playlist$markFinished(ItemStack.EMPTY, -1);
        }
    }

    @Unique
    private boolean playlist$tickUrlDisc(JukeboxBlockEntity jukebox, Level level, ItemStack record) {
        int duration = UrlDiscCompat.durationTicks(record);
        BlockPos pos = jukebox.getBlockPos();
        if (playlist$urlRecord != record) playlist$urlRecord = ItemStack.EMPTY;
        if (duration < 0) return false;
        if (Playlists.hasPlaylist(level, pos)) {
            if (playlist$urlRecord != record) {
                playlist$urlRecord = record;
                jukebox.setChanged();
            }
        } else if (playlist$urlRecord != record) {
            return false;
        }
        if (playlist$hasCompletion(record)) return true;

        // URL disc listeners play the audio locally. Use the saved duration or a
        // bounded default instead of the mods' silent placeholder song.
        JukeboxSongPlayer player = jukebox.getSongPlayer();
        if (player.isPlaying() && player.getTicksSinceSongStarted() < duration) {
            ((UrlSongPlayer) player).playlist$withDuration(duration, () -> player.tick(level, jukebox.getBlockState()));
            return true;
        } else if (player.isPlaying()) {
            player.stop(level, jukebox.getBlockState());
        }
        if (duration > 0 || playlist$resync != null && playlist$resync.tracks(record)) {
            UrlDiscCompat.stop(level, pos, record);
        }
        playlist$markFinished(record, 0);
        return true;
    }


    @Unique
    private void playlist$syncPlayback(JukeboxBlockEntity jukebox, ServerLevel level, ItemStack record, boolean custom) {
        BlockPos pos = jukebox.getBlockPos();
        JukeboxSongPlayer player = jukebox.getSongPlayer();
        int urlDuration = custom ? -1 : UrlDiscCompat.durationTicks(record);
        boolean active = !custom && !record.isEmpty() && playlist$advanceDelay < 0
                && player.isPlaying();
        boolean playing = active && (record == playlist$urlRecord || Playlists.hasPlaylist(level, pos));
        boolean detached = active && !playing && playlist$resync != null && playlist$resync.release(record);
        if (playing || detached) level.getChunkAt(pos).setUnsaved(true);
        if (detached) return;
        int song = playing && urlDuration < 0 ? level.registryAccess().registryOrThrow(Registries.JUKEBOX_SONG).getId(player.getSong()) : -1;
        if (song >= 0 || playing && urlDuration > 0 || playlist$resync != null) {
            if (playlist$resync == null) playlist$resync = new JukeboxResync();
            if (urlDuration > 0) {
                UrlDiscCompat.syncListeners(playlist$resync, level, pos, record, player.getTicksSinceSongStarted(),
                        playing, playlist$restored);
            } else {
                playlist$resync.tick(level, pos, song >= 0 ? record : null, player.getTicksSinceSongStarted(),
                        song, 1011, playlist$restored);
            }
        }
        playlist$restored = false;
    }

    @Override public void playlist$customFinished() {
        playlist$markFinished(playlist$current(), 20);
    }

    @Unique
    private boolean playlist$hasCompletion(ItemStack current) {
        return playlist$advanceDelay >= 0 && !current.isEmpty()
                && current == playlist$finishedItem && current.getCount() == playlist$finishedCount;
    }

    @Unique
    private void playlist$markFinished(ItemStack record, int delay) {
        boolean pending = playlist$advanceDelay >= 0;
        playlist$advanceDelay = delay;
        playlist$finishedItem = record;
        playlist$finishedCount = record.getCount();
        if (pending != (delay >= 0)) ((BlockEntity) (Object) this).setChanged();
    }

    @Redirect(method = "loadAdditional", at = @At(value = "INVOKE",
            target = "Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V"))
    private <T> void playlist$restoreDuration(Optional<T> saved, Consumer<T> restore) {
        JukeboxBlockEntity jukebox = (JukeboxBlockEntity) (Object) this;
        int duration = UrlDiscCompat.durationTicks(playlist$current());
        ((UrlSongPlayer) jukebox.getSongPlayer()).playlist$withDuration(duration, () -> saved.ifPresent(restore));
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void playlist$load(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries, CallbackInfo ci) {
        playlist$cursor = tag.contains("playlist_position") ? tag.getInt("playlist_position") : -1;
        ItemStack current = playlist$current();
        playlist$restored = !current.isEmpty();
        playlist$urlRecord = tag.getInt("jukebox_playlists:url_record") != 0
                && !current.isEmpty() && UrlDiscCompat.durationTicks(current) >= 0 ? current : ItemStack.EMPTY;
        boolean pending = tag.getInt("jukebox_playlists:advance_pending") != 0 && !current.isEmpty();
        if (!pending && !current.isEmpty() && !LazoDiscsCompat.isCustom(current)
                && !((JukeboxBlockEntity) (Object) this).getSongPlayer().isPlaying()) {
            long saved = tag.contains("ticks_since_song_started") ? tag.getLong("ticks_since_song_started") : -1;
            if (saved >= 0) {
                int duration = UrlDiscCompat.durationTicks(current);
                pending = duration >= 0 ? saved >= duration
                        : JukeboxSong.fromStack(registries, current).filter(song -> song.value().hasFinished(saved)).isPresent();
            }
        }
        playlist$advanceDelay = pending ? (LazoDiscsCompat.isCustom(current) ? 20 : 0) : -1;
        playlist$finishedItem = pending ? current : ItemStack.EMPTY;
        playlist$finishedCount = pending ? current.getCount() : 0;
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void playlist$save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries, CallbackInfo ci) {
        Level level = ((BlockEntity) (Object) this).getLevel();
        if (level == null || Platform.isClient(level)) return;
        if (playlist$cursor >= 0) tag.putInt("playlist_position", playlist$cursor);
        if (playlist$hasCompletion(playlist$current())) tag.putInt("jukebox_playlists:advance_pending", 1);
        if (!playlist$urlRecord.isEmpty() && playlist$urlRecord == playlist$current()) {
            tag.putInt("jukebox_playlists:url_record", 1);
        }
    }
}
