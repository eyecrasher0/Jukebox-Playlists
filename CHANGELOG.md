# Changelog

## 1.1.3

- Preserve the current disc and elapsed playback when the jukebox chunk unloads.
- Resume sound for returning players. Clients with the mod can seek to the saved position.
- Keep the full playback position for tracks longer than an hour, including recorded VinURL discs.
- Let the current disc finish after the playlist chest is removed, and preserve the queue through chunk reloads while detached.
- Resume VinURL 1.6.2 discs on Fabric for Minecraft 1.21 and 1.21.1.
- Preserve Music Box disc settings on resume and prevent a late download from restarting a replaced recording.
- Advance the queue when the saved disc has already finished and release the audio stream and channel when playback is stopped.
- Stop VinURL audio at the jukebox without canceling a shared download.
- Start a fresh disc at the beginning when it is reinserted on Forge 1.7.10.

## 1.1.2

- Added optional Music Box and VinURL disc playback on compatible Minecraft and loader versions. Playlists use the disc's saved duration, default to five minutes when it has none, and skip blank discs.

## 1.1.1

- Added singleplayer and LAN support for Fabric, Forge and NeoForge. The host runs the playlist, and players can join without the mod.
- Restored the saved track when the host reopens a world on Forge 1.7.10, 1.8.9 and 1.12.2.
- Playlists honor LazoDiscs playback permissions and recognize track completion on the older LazoDiscs 1.0.8 builds.

## 1.1.0

- Added one plugin for Paper, Purpur, Spigot and Folia, with region scheduling on Folia.
- Added Forge builds for Minecraft 1.7.10, 1.8.9 and 1.12.2, including automatic timing for bundled mod sounds.
- Jukebox Playlists now runs on dedicated servers. Players can join without installing Jukebox Playlists.
- Playlist swaps preserve full item stacks. The Bukkit port saves queue positions and follows LazoDiscs playback sessions.
- Playlists respect chest locks and advance after unlocking. Bukkit playlists check the depositor's `lazodiscs.play` permission before starting a recording from the chest or repeating it.
- The Bukkit port recognizes playable items from the native jukebox song component. The older Forge ports replay a lone record without delaying the next loop.

## 1.0.1 — 2026-10-18

- Автоматическое определение длительности модовых пластинок в Minecraft 1.16.5–1.19 по звукам внутри мода.
- Удалена ручная настройка длительности треков.
- Учтены вложенные звуковые события и скорость воспроизведения.
- Каждая папка версии собирается самостоятельно.

## 1.0.0 — 2026-10-17

- Плейлисты из одиночного сундука над проигрывателем для Minecraft 1.16.5–26.3.
- 90 сборок для Fabric, Forge и NeoForge.
- Поддержка записей LazoDiscs с переключением по фактическому завершению аудио.
