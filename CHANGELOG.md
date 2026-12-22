# Changelog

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
