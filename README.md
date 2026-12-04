# Jukebox Playlists

Turn a chest above a jukebox into a looping music disc playlist in Minecraft.

[Download](https://github.com/eyecrasher0/Jukebox-Playlists/releases) · [Changelog](CHANGELOG.md)

| Server | Minecraft | Installation |
|---|---|---|
| Fabric | 1.16.5–26.3 | Matching JAR and Fabric API in `mods/` |
| Forge | 1.7.10, 1.8.9, 1.12.2, and 1.16.5–26.3 where Forge builds exist | Matching JAR in `mods/` |
| NeoForge | 1.20.1–26.3 | Matching JAR in `mods/` |
| Paper, Purpur, Spigot, Folia | 1.7.10 (Paper), 1.12.2, and 1.16.5–26.3 where official builds exist | The same Bukkit JAR in `plugins/` |

For singleplayer or LAN, install the matching mod in the host's Minecraft instance. For a dedicated server, install the matching JAR on the server. Players can join without Jukebox Playlists.
Place a single chest directly above a jukebox and add music discs. Each completed track returns to the chest, and the jukebox takes the next disc in slot order. The queue loops automatically.
When the jukebox chunk unloads, the playlist saves its current track and elapsed time. Install the matching mod on the client to hear the track resume from that position. A vanilla client starts the current disc from the beginning while the server keeps the playlist on its saved schedule. LazoDiscs handles its own voice playback.
Vanilla and modded discs need no duration configuration. LazoDiscs recordings use their actual playback completion on supported LazoDiscs and Plasmo Voice setups. Forge 1.20.2 with LazoDiscs 1.0.7 uses the Plasmo Voice fix from the [1.0.1 release](https://github.com/eyecrasher0/Jukebox-Playlists/releases/tag/v1.0.1).
Music Box and VinURL are optional. Their recorded discs use the duration stored on the disc, with a five-minute default when no duration is available. Blank discs stay in the chest. Players hear URL audio through the corresponding disc mod.
On Fabric, Forge and NeoForge, playlists skip LazoDiscs recordings when the LazoDiscs setting requires player permission. Players with permission can still start a recording at the jukebox.
Use an unlocked chest for the playlist. On Bukkit, starting a LazoDiscs recording from the chest or repeating it requires its depositor to be online with `lazodiscs.play`. On Folia, that player must be in the jukebox's region when playback starts. LazoDiscs handles resuming recordings already in the jukebox after a chunk reload.

Run `./gradlew build` in `bukkit/` or in the relevant loader and version directory. Launch the Bukkit wrapper with JDK 17 or newer. The plugin targets Java 8.

Launch Fabric 1.16.5–1.20.4 with JDK 21 and provide JDK 17 for its compiler toolchain. Use JDK 8 for Forge 1.7.10, 1.8.9 and 1.12.2. For other loader builds, use the JDK specified by the toolchain in `build.gradle`.

ForgeGradle 7 builds also need JDK 25 available to Gradle for Minecraft Mavenizer.

[GPL-3.0-only](LICENSE)
