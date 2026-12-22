# PraxiOS: Better Planes 1.0.0

First public release of the Paper/Folia-compatible aircraft plugin.

## Highlights

- Gyrocopter, scout biplane, floatplane and twin-engine cargo aircraft
- Survival crafting, interactive recipes and strict vanilla-ingredient protection
- Comfort and pilot controls, stall, hover, autorotation and unmanned descent
- Passenger seats, cargo, fuel, repairs, upgrades and safe packing
- 54-slot Aviation Hub, fleet overview, trust permissions and ownership transfers
- Optional 32×32 resource pack with real mono Ogg Vorbis engine sounds
- Entity-bound 3D audio, dynamic RPM and a second engine voice for Cargo Twin
- AUTO, resource-pack, vanilla and muted audio preferences stored in SQLite

## Requirements

- Java 25
- Paper 26.3 (tested with Paper 26.3 build 277)
- Plain Spigot is not tested or officially supported

## Installation

Place the JAR in `plugins/` and start the server. Distribute the optional resource pack to players. See `README.md` for configuration, commands, permissions and upgrades.

## Verification

Gradle and Maven builds succeeded. The extracted source archive was independently rebuilt with both toolchains and produced byte-identical artifacts per toolchain. Paper integration and real restart checks passed. All OGG files were decoded and validated.

A small visual wobble may remain during acceleration and was accepted during live review. Vanilla-Spigot compatibility is not claimed.

## Release artifacts

- `PraxiOS-BetterPlanes-1.0.0.jar` – `4ec5865c992c757269e4131a4bd1106c4b0c64cefd4dabc4ca52e28e4dba7fb4`
- `PraxiOS-BetterPlanes-ResourcePack-26.3.zip` – `8d3a2b4e60b57178bc888f632511fe185886dae3d6d62bcd54a620cce522552a`
- `PraxiOS-BetterPlanes-Source-1.0.0.zip` – `de9bcf3d19273c9cd5eb888cff55bb756656cfa094c579c64823c560745c8738`
- `PraxiOS-BetterPlanes-1.0.0.zip` – `a075182420707b0149c6059f2dd4878c4811e553196126db27133a460fb778f9`

License: GNU AGPL-3.0-or-later. See `LICENSE` and `NOTICE.txt`.
