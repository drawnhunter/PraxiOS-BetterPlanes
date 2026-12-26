# Changelog

## 1.1.2 – 2026-12-26

### Critical idle-performance fix

- Removed synchronous `Location#getChunk()` calls from the chunk-unload path; chunk ownership now uses coordinate comparisons only and cannot trigger an unload/load feedback loop.
- Duplicate plane roots are recognized by UUID value, remembered per root entity and logged only once per plane conflict. Both roots remain locked and none is automatically deleted.

## 1.1.1 – 2026-12-25

### Landing and beacon fixes

- Added a guarded touchdown path for steep descents so aircraft level onto solid ground instead of remaining stuck with zero speed and no detected ground.
- Hardened satellite-dish custom-model metadata and added an explicit vanilla iron-trapdoor texture fallback.
- Improved legacy message fallback and added localized beacon configuration names and lore for categories and visibility.
- Added optional Sculk vibration radio waves for online beacons, with exactly one entity task per active dish and immediate shutdown on offline, removal, chunk unload or plugin shutdown.

## 1.1.0 – 2026-12-25

### Airfield radio beacons and navigation

- Added craftable piston-based radio beacons with owner configuration, categories, private/shared/public visibility and public-beacon limits.
- Added animated satellite-dish displays with separate offline/online 32×32 textures and compact 3D models; normal pistons and iron trapdoors retain their vanilla appearance.
- Added redstone-controlled extension/retraction, safe placement and breaking, explosion and foreign-piston protection, duplicate healing and persistent SQLite storage.
- Added the beacon navigation GUI, `/bp nav`, `/bp nav off`, cockpit compass BossBar and GPS course guidance for aircraft with the autopilot stabilizer.
- Added automatic manual-handover inside the configured approach radius and immediate signal-loss handling.

### Automated hangar and pier docks

- Added nearby hopper docks for refueling, cargo loading and cargo unloading without a dock-specific global hopper-event listener.
- Added copper-variant fuel docks, iron-block loading docks, floor/under-iron unloading docks and anti-loop rules.
- Added vanilla hopper redstone-disable support, claim checks, protected-item guards, large-fuel overflow protection and configurable transfer limits.
- Dock work sleeps after three idle cycles and only runs while aircraft and hoppers belong to the same Folia region. Transfers requiring claim checks pause while the owner is offline.

### Verification and assets

- Updated all supplied sprites to 32×32 RGBA using nearest-neighbor scaling and retained vanilla resource-pack fallbacks.
- Added navigation bearing/compass coverage and hardened delayed beacon refreshes against removed blocks.
- Load beacons only after SQLite schema migration and prevent all new dock tasks once plugin shutdown begins.
- Release verification covers Gradle, Maven, extracted-source reproducibility, Paper integration and a real server restart.

## 1.0.0 – 2026-12-22

Initial public release of PraxiOS: Better Planes.

### Aircraft and physics

- Added Gyrocopter, Scout Biplane, Floatplane and Cargo Twin with survival crafting.
- Added comfort and pilot control profiles, throttle, braking, reverse, stall, hover, autorotation and unmanned descent.
- Added passenger seats, cargo, fuel, repairs, safe disassembly and original-state packing.
- Added tolerant ground collision handling and controlled descent at block edges.
- Reduced redundant display transformations, rotations and teleport updates.
- Kept idle planes in a zero-tick state and used the existing entity physics task for audio pulses.

### Fleet and UI

- Added the 54-slot Aviation Hub, pilot compendium, written handbook and interactive recipe catalog.
- Added fleet and shared-plane overviews, read-only remote dashboards, trust permissions and ownership transfers.
- Added optional fleet limits with groups and numeric permissions; packed planes are excluded.
- Added `/bp give` with tab completion and backward-compatible item commands.
- Added strict vanilla-ingredient checks to prevent Slimefun items being consumed as vanilla ingredients.

### Audio and resource pack

- Added 32×32 item textures and string/legacy custom-model mappings.
- Added four real mono 44.1 kHz Ogg Vorbis engine sounds.
- Added entity-bound 3D audio, throttle-dependent pitch, Cargo Twin's dual engine voice and low-fuel warnings.
- Added persistent `AUTO`, `RESOURCE_PACK`, `VANILLA` and `MUTED` preferences and a vanilla fallback.
- Added `tools/build_plane_sounds.py` for synthesis, custom samples, conversion, packaging and validation.

### Verification

- Built successfully with Gradle and Maven on Java 25.
- Rebuilt the extracted source archive with both toolchains and verified byte-identical artifacts per toolchain.
- Passed Paper integration and real process-restart checks, including persistence, model transforms, ledge movement, reverse, air braking and audio preferences.
- Verified all OGG files by decoding them after encoding.

### Known limitation

A small visual wobble can remain during acceleration. It was reviewed in the live acceptance test and considered acceptable; rendering improvements may continue in later releases.
