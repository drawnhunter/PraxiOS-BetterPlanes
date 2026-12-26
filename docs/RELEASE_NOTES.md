# PraxiOS: Better Planes 1.1.2

Critical hotfix for an idle chunk unload/load feedback loop, plus the 1.1.1 landing and beacon fixes.

## Critical fix in 1.1.2

- Chunk unloading now compares coordinates only and never synchronously reloads a plane's chunk.
- Duplicate roots use UUID value comparison, are remembered per entity and logged once without automatic deletion.

## Fixes in 1.1.1

- Steep descents now settle onto safe solid ground instead of leaving the aircraft tilted and unable to move.
- Satellite-dish model metadata and the vanilla iron-trapdoor texture fallback are hardened.
- Beacon configuration uses localized names and lore, including legacy message files without beacon keys.
- Online beacons can emit optional Sculk vibration waves with zero-tick offline behavior.

## 1.1.0 feature set

- Craftable upward-facing piston beacons with animated satellite-dish displays
- Owner configuration for names, categories, dish direction and private/shared/public visibility
- Redstone on/off control, safe breaking, explosion and foreign-piston protection, chunk healing and SQLite persistence
- Beacon selection through `/bp nav`, the Aviation Hub and cockpit dashboard
- Cockpit BossBar with distance, compass bearing, course deviation and approach progress
- GPS steering for aircraft with the autopilot stabilizer and automatic manual handover near the target
- Immediate signal-loss handling when a targeted beacon is disabled or removed
- Nearby hopper docks for fuel, cargo loading and cargo unloading without a dock-specific global hopper listener
- Copper-variant fuel docks, iron-block loaders, floor/under-iron unloaders and anti-loop rules
- Vanilla hopper redstone-disable support, claim checks, protected-item guards and large-fuel overflow protection
- Zero-tick dock sleep after three idle cycles and same-region checks for Folia
- Supplied beacon/dish sprites scaled to 32×32 RGBA with nearest-neighbor filtering and compact custom 3D models

All 1.0.0 aircraft, fleet, cargo, upgrade, recipe and engine-audio features remain included.

## Requirements

- Java 25
- Paper 26.3 (tested with Paper 26.3 build 277)
- Plain Spigot is not tested or officially supported

## Upgrade and configuration

Keep the existing `plugins/PraxiOS-BetterPlanes/` directory and replace the 1.0.0 JAR with `PraxiOS-BetterPlanes-1.1.2.jar`, then restart the server. The beacon table is created non-destructively after the existing SQLite schema has been verified. Existing pilot preferences and the `audio_mode` migration remain intact.

Configure the new systems under `beacons` and `hangar-dock` in `config.yml`. Distribute the updated `PraxiOS-BetterPlanes-ResourcePack-26.3.zip` for the beacon item and animated dish models; vanilla piston and iron-trapdoor fallbacks remain unchanged.

On Folia, aircraft and dock hoppers must belong to the same region. Claim-protected transfers pause while the aircraft owner is offline. See `README.md` for recipes, commands, dock patterns and operational details.

## Verification

The standard Gradle and Maven builds completed successfully without compiler or build-script warnings. Resource-pack JSON, 32×32 RGBA textures, ZIP integrity and Ogg Vorbis headers were validated. The final Paper verification covers a simulated 1.0.0 database without the beacon table, all integration checks and a real process restart.

A small visual wobble may remain during acceleration and was accepted during the 1.0.0 live review. Vanilla-Spigot compatibility is not claimed.

## Release artifacts

- `PraxiOS-BetterPlanes-1.1.2.jar` – server plugin
- `PraxiOS-BetterPlanes-ResourcePack-26.3.zip` – optional textures and engine audio
- `PraxiOS-BetterPlanes-Source-1.1.2.zip` – corresponding AGPL source
- `PraxiOS-BetterPlanes-1.1.2.zip` – complete bundle
- `SHA256SUMS.txt` – artifact checksums

License: GNU AGPL-3.0-or-later. See `LICENSE` and `NOTICE.txt`.
