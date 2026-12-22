# PraxiOS: Better Planes

[![Build](https://github.com/drawnhunter/PraxiOS-BetterPlanes/actions/workflows/build.yml/badge.svg)](https://github.com/drawnhunter/PraxiOS-BetterPlanes/actions/workflows/build.yml)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL%20v3-blue.svg)](LICENSE)

PraxiOS: Better Planes adds four flyable aircraft classes to Paper servers: a gyrocopter, scout biplane, floatplane and twin-engine cargo plane. It includes survival crafting, pitch/stall physics, passenger seats, cargo, modules, fleet management, safe packing, interactive recipes and entity-bound 3D engine audio.

## Requirements

- **Java 25**
- **Paper 26.3** (tested with Paper `26.3-277`)
- Folia-compatible scheduling is supported by the plugin architecture
- Plain Spigot without Paper is **not tested or officially supported**
- No database server or other plugins are required
- SQLite JDBC, including native libraries, is bundled in the JAR

Optional integrations: Vault, PlaceholderAPI, BlockLords, CannabisCraft and BetterHorses.

## Downloads

Download the latest packages from [GitHub Releases](https://github.com/drawnhunter/PraxiOS-BetterPlanes/releases/latest):

- `PraxiOS-BetterPlanes-1.0.0.jar` – server plugin
- `PraxiOS-BetterPlanes-ResourcePack-26.3.zip` – optional item textures and engine audio
- `PraxiOS-BetterPlanes-Source-1.0.0.zip` – corresponding AGPL source
- `PraxiOS-BetterPlanes-1.0.0.zip` – complete bundle

The resource pack is optional. Players without it can use the vanilla audio fallback.

## Installation

1. Back up the server and `plugins/PraxiOS-BetterPlanes/`.
2. Place `PraxiOS-BetterPlanes-1.0.0.jar` in `plugins/`.
3. Start the server with Java 25 and Paper 26.3.
4. Check the log for `SQLite JDBC verified with SELECT 1; database ready`.
5. Optionally distribute `PraxiOS-BetterPlanes-ResourcePack-26.3.zip` to players.
6. Open `/bp` in game.

For upgrades, keep the existing database and configuration. The plugin migrates older pilot preferences, including the `audio_mode` column, automatically. Run `/bp reload` after replacing the JAR.

## Aircraft

| Aircraft | Seats | Cargo | Main characteristics |
|---|---:|---:|---|
| Gyrocopter | 1 | 6 slots | Agile, can hover and uses fuel while hovering |
| Scout Biplane | 2 | 9 slots | Classic two-seat biplane |
| Floatplane | 2 | 18 slots | Water-capable aircraft |
| Cargo Twin | 4 | 36 slots | Twin-engine freight aircraft with two audio voices |

Modules include an extra fuel tank, reinforced propeller, amphibious floats, emergency parachute and autopilot stabilizer.

## Controls

| Profile | Throttle | Brake / reverse | Nose up | Nose down |
|---|---|---|---|---|
| Comfort | `W` | `S` | `Space` | `Ctrl` |
| Pilot | `Ctrl` | `Space` | `W` | `S` |

- `A` and `D`: turn and bank
- Mouse look remains free and does not steer the aircraft
- `F`: cockpit dashboard
- `Shift`: dismount; use double-Shift for emergency exit at altitude
- Motor starts when throttle is applied and stops when the pilot dismounts on the ground

## Aviation Hub and fleet

`/bp` opens the 54-slot Aviation Hub with:

- owned and shared aircraft
- interactive crafting recipes and linked components
- written pilot handbook
- control profile selector
- ownership transfer offers
- engine audio mode selector

Dashboards more than 12 blocks away or in another world are read-only. Packed aircraft do not count against the optional fleet limit. The limit is disabled by default and supports groups and numeric permissions.

## Engine audio

The resource pack contains real mono Ogg Vorbis files at 44.1 kHz:

- `engine_start.ogg`
- `engine_loop.ogg`
- `engine_stop.ogg`
- `engine_sputter.ogg`

Audio follows the aircraft entity instead of being replayed at stale coordinates. Pitch responds to throttle. Cargo Twin has a second, slightly detuned engine voice. Low fuel triggers a sputter warning.

Players can select `AUTO`, `RESOURCE_PACK`, `VANILLA` or `MUTED` in the Aviation Hub (slot 31) or cockpit (slot 29). Preferences are stored in SQLite.

Custom WAV, MP3 or OGG samples can be placed in `tools/raw_sounds/`. Run `python tools/build_plane_sounds.py` to downmix, normalize, encode and validate them. The script also synthesizes deterministic fallback sounds when no samples are supplied.

## Commands

### Player

- `/bp` – Aviation Hub
- `/bp book` – receive the pilot compendium
- `/bp recipes` – interactive recipe catalog
- `/bp control <comfort|pilot>` – select control profile
- `/bp accept` / `/bp deny` – respond to an ownership offer
- Right-click with the pilot compendium – open the hub

### Administration

- `/bp give <player> <item> [amount]` – give kits, parts, modules, tools or books
- `/bp part`, `/bp module`, `/bp wrench` – backward-compatible aliases
- `/bp inspect <player>` – inspect a player's fleet
- `/bp repair` – repair the targeted aircraft
- `/bp reload` – reload configuration, messages and recipes

## Permissions

- `praxios.planes.use` – default: all players
- `praxios.planes.craft.parts`, `.kits`, `.tools`, `.modules` – default: all players
- `praxios.planes.rename` – default: all players
- `praxios.planes.rename.color` – default: OP
- `praxios.planes.admin` – default: OP
- `praxios.planes.limit.unlimited` – default: disabled
- `praxios.planes.group.<name>` – group from `fleet-limit.groups`
- `praxios.planes.limit.<number>` – direct numeric limit

## Building

Both build systems use Java 25.

```bash
./gradlew clean build
./mvnw clean package -B -ntp
```

The Gradle artifact is written to `build/libs/PraxiOS-BetterPlanes-1.0.0.jar`. Maven writes the shaded artifact to `target/PraxiOS-BetterPlanes-1.0.0.jar`. Reproducibility has been verified independently from the extracted source archive with both toolchains.

Run the sound pipeline with:

```bash
python tools/build_plane_sounds.py
```

NumPy is used for synthesis. Encoding uses global ffmpeg when available or a local `imageio-ffmpeg` installation. No ffmpeg binary is bundled in the source archive.

## Release notes and known limitation

See [CHANGELOG.md](CHANGELOG.md) and the [German SpigotMC handover](GEMINI_SPIGOTMC_RELEASE_PROTOKOLL.md).

A small visual wobble may remain during acceleration. It was reviewed during the live acceptance test and considered acceptable. Rendering is still being refined; no claim is made that all interpolation effects are eliminated.

## License

PraxiOS: Better Planes is licensed under **GNU AGPL-3.0-or-later**. See [LICENSE](LICENSE) and [NOTICE.txt](NOTICE.txt).

The corresponding source is supplied in this repository and as `PraxiOS-BetterPlanes-Source-1.0.0.zip` in each release. Third-party components retain their respective licenses.
