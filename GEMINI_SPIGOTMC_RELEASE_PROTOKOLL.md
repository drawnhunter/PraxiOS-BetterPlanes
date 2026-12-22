# PraxiOS: Better Planes 1.0.0 – Übergabeprotokoll für Gemini / SpigotMC

**Stand:** 22. Dezember 2026  
**Freigabestatus:** Von Alexander im Live-Spiel als abnahmefähig bestätigt  
**Ziel:** Veröffentlichung auf SpigotMC.org

## 1. Auftrag für Gemini

Erstelle aus diesem Protokoll einen vollständigen SpigotMC-Eintrag. Die Veröffentlichung soll die Funktionen verständlich präsentieren, ohne nicht nachgewiesene Kompatibilität oder Perfektion zu versprechen.

**Wichtige Einordnung:** SpigotMC ist die Veröffentlichungsplattform. Als Serverziel werden **Paper 26.3 und Folia-kompatible Server** genannt. Native Unterstützung für Vanilla-Spigot wurde nicht getestet und darf nicht zugesagt werden.

**Empfohlener Titel:**  
`PraxiOS: Better Planes – Flugzeuge, Gyrocopter & 3D-Motorsound`

**Kurzbeschreibung:**  
Crafte und fliege Gyrocopter, Doppeldecker, Wasserflugzeuge und Frachtflugzeuge – mit realer Flugphysik, Passagiersitzen, Fracht, Modulen, Flottenverwaltung, optionalen 32×32-Texturen und räumlichem 3D-Motorsound.

## 2. Release-Artefakte

| Datei | Zweck | SHA-256 |
|---|---|---|
| `PraxiOS-BetterPlanes-1.0.0.jar` | Produktions-Plugin für den Server | `4ec5865c992c757269e4131a4bd1106c4b0c64cefd4dabc4ca52e28e4dba7fb4` |
| `PraxiOS-BetterPlanes-ResourcePack-26.3.zip` | Optionale Texturen und Motorsounds | `8d3a2b4e60b57178bc888f632511fe185886dae3d6d62bcd54a620cce522552a` |
| `PraxiOS-BetterPlanes-Source-1.0.0.zip` | Vollständige AGPL-Quellen inklusive Buildsystemen und Soundgenerator | `de9bcf3d19273c9cd5eb888cff55bb756656cfa094c579c64823c560745c8738` |
| `PraxiOS-BetterPlanes-1.0.0.zip` | Gesamtpaket mit JAR, Resourcepack und Source | `a075182420707b0149c6059f2dd4878c4811e553196126db27133a460fb778f9` |

**Downloadempfehlung für SpigotMC:**
- Hauptdownload: `PraxiOS-BetterPlanes-1.0.0.zip`
- Optionaler separater Download: `PraxiOS-BetterPlanes-ResourcePack-26.3.zip`
- Quellcode: `PraxiOS-BetterPlanes-Source-1.0.0.zip`
- Vor Veröffentlichung einen öffentlichen Repository-Link ergänzen; keinen nicht vorhandenen GitHub-Link erfinden.

## 3. Systemanforderungen

- **Java:** 25
- **Server:** Paper 26.3, getestet mit Paper `26.3-277-ver/26.3@1f0289c`
- **Folia:** Unterstützung ist im Plugin deklariert und die Abläufe verwenden den `FoliaScheduler`
- **Spigot ohne Paper:** Nicht getestet und nicht versprochen
- **Weitere Plugins:** Nicht erforderlich
- **Optionale Integrationen:** Vault, PlaceholderAPI, BlockLords, CannabisCraft, BetterHorses
- **SQLite:** Bereits einschließlich nativer Bibliotheken im JAR enthalten; keine externe Datenbank nötig
- **Resourcepack:** Optional, wird für die Custom-Modelle und Custom-Motorsounds benötigt

## 4. Kernfunktionen für die Produktbeschreibung

### Flugzeugklassen

- **Gyrocopter:** wendig, darf schweben, verbraucht dabei weiterhin Treibstoff
- **Scout Biplane:** klassischer Doppeldecker mit zwei Sitzen
- **Floatplane:** Wasserflugzeug mit zwei Sitzen und erweitertem Frachtraum
- **Cargo Twin:** viersitziges Frachtflugzeug mit zwei Motoren und 36 Frachtslots

### Steuerung

| Modus | Gas / Motorbereitschaft | Bremse / Rückwärts | Hoch | Runter |
|---|---|---|---|---|
| Komfort | `W` | `S` | `Space` | `Strg` |
| Profi | `Strg` | `Space` | `W` | `S` |

- `A` und `D`: lenken und neigen das Flugzeug
- Maus-Umschauen bleibt frei und steuert die Fluglage nicht
- Motorstart beim Gas geben; Motorstopp beim bodennahen Aussteigen
- `Shift` nur zum Aussteigen; in größerer Höhe Doppel-Shift als Notausstieg
- `F`: Cockpit-Dashboard
- Autopilot-Modul optional über Dashboard oder Tastenkombination

### Flug- und Bodenphysik

- Stall-Sinkflug für Flächenflugzeuge
- Gyrocopter-Schwebeflug und Autorotation
- Unbemannte Flugzeuge sinken kontrolliert bis Boden oder Wasser
- Tolerante Boden-Kollisionsbox und Laufwerkskontakte
- Kontrollierte Vertikalbewegung an Blockkanten
- Rückwärtsfahren ohne Tasten-Spammen
- 0-Tick-Idle für ungenutzte Flugzeuge
- Keine globalen Dauer-Scheduler pro Flugzeug; die Audio-Pulse laufen im vorhandenen Entity-Physiktask

### Flotte und Interaktion

- Sichere Demontage mit Schraubenschlüssel und verpacktem Originalzustand
- Treibstoff, Reparatur, Hüllenstatus und Module
- Eigene und mitgenutzte Flugzeuge in der Flottenübersicht
- Trust-/Rechtesystem und Besitzübergaben
- 54-Slot-Aviation-Hub mit Flotte, Rezepten, Hilfebuch, Steuerprofil und Audio
- Dashboards außerhalb von 12 Blöcken oder in anderen Welten nur lesend
- Standardmäßig deaktiviertes Flottenlimit mit Gruppen- und Zahlenpermissions
- Verpackte Flugzeuge zählen nicht gegen das Limit

### 3D-Motorsound

- `engine_start.ogg`, `engine_loop.ogg`, `engine_stop.ogg`, `engine_sputter.ogg`
- Echte Mono-Ogg-Vorbis-Dateien mit 44.100 Hz
- Entitygebundener Klang, der sich mit dem Flugzeug bewegt
- Schubabhängige Drehzahl und klassenspezifische Lautstärke
- Cargo Twin mit leicht verstimmtem zweitem Motorimpuls
- Kraftstoffwarnung unter 5 %
- Audio-Modi: `AUTO`, `RESOURCE_PACK`, `VANILLA`, `MUTED`
- Vanilla-Fallback, wenn kein Pack erkannt wird
- Umschalter im Hub auf Slot 31 und im Cockpit auf Slot 29
- Spielerbezogene, persistente Speicherung in SQLite

### Resourcepack und Rezepte

- 17 Custom-Texturen als 32×32-RGBA
- String- und Legacy-Custom-Model-Data-Zuordnungen
- Interaktiver Rezeptkatalog mit verlinkten Bauteilen
- Reine Vanilla-Zutaten werden geprüft; Slimefun-Items werden nicht versehentlich als Vanilla-Zutaten verbraucht
- Piloten-Kompendium und separates geschriebenes Hilfebuch

## 5. Installation

1. Server und Welt vollständig sichern.
2. `PraxiOS-BetterPlanes-1.0.0.jar` in den `plugins/`-Ordner legen.
3. Server mit Java 25 und Paper 26.3 starten.
4. Log auf `SQLite JDBC verified with SELECT 1; database ready` kontrollieren.
5. `PraxiOS-BetterPlanes-ResourcePack-26.3.zip` den Spielern als Client-Resourcepack bereitstellen.
6. Optional die Server-Resourcepack-Einstellungen in `plugins/PraxiOS-BetterPlanes/config.yml` konfigurieren.
7. `/bp` im Spiel öffnen und Rezepte, Hilfebuch und Audioeinstellungen prüfen.

**Upgrade von einer älteren Version:**
- Vorherige JAR und `plugins/PraxiOS-BetterPlanes/` sichern.
- Alte JAR ersetzen und kontrolliert neu starten.
- Keine Datenbankdatei löschen oder manuell migrieren.
- Alte Config- und Sprachdateien bleiben erhalten; neue Schlüssel besitzen Fallbacks beziehungsweise werden ergänzt.
- `audio_mode` wird bei bestehenden `praxios_pilot_prefs`-Tabellen automatisch per sicherem `ALTER TABLE` ergänzt.
- Danach `/bp reload` ausführen.

## 6. Wichtige Konfiguration

```yaml
remote-interaction-radius: 12.0
fleet-limit:
  enabled: false
  default: 3
  groups:
    vip: 5
    mvp: 10
    airline: 25
audio:
  enabled: true
  master-volume-multiplier: 1.0
  assume-pack-installed: false
  vanilla-fallback-enabled: true
resource-pack:
  send-on-join: false
  url: ""
  sha1: ""
  required: false
```

- `fleet-limit.enabled` bleibt standardmäßig aus.
- `audio.assume-pack-installed: true` nur verwenden, wenn die Spieler das Pack sicher besitzen.
- Spieler können alternativ manuell `RESOURCE_PACK` auswählen.
- Bei aktivierter Server-Resourcepack-Verteilung müssen HTTPS-URL und SHA-1 korrekt gesetzt werden.

## 7. Befehle und Berechtigungen

### Spielerbefehle

- `/bp`: Aviation Hub öffnen
- `/bp book`: Piloten-Kompendium erhalten
- `/bp recipes`: interaktiven Rezeptkatalog öffnen
- `/bp control <comfort|pilot>`: Steuerprofil wechseln
- `/bp accept`, `/bp deny`: Besitzübergabe annehmen oder ablehnen
- Rechtsklick mit dem Piloten-Kompendium: Aviation Hub

### Adminbefehle

- `/bp give <Spieler> <Item> [Anzahl]`: Itemvergabe mit Tab-Completion
- `/bp part`, `/bp module`, `/bp wrench`: abwärtskompatible Aliase
- `/bp inspect <Spieler>`: Flotte eines Spielers prüfen
- `/bp repair`: gezieltes Flugzeug administrativ reparieren
- `/bp reload`: Config, Sprache und Rezepte neu laden

### Permissions

- `praxios.planes.use`: standardmäßig alle Spieler
- `praxios.planes.craft.parts`, `.kits`, `.tools`, `.modules`: standardmäßig alle Spieler
- `praxios.planes.rename`: standardmäßig alle Spieler
- `praxios.planes.rename.color`: standardmäßig OP
- `praxios.planes.admin`: standardmäßig OP
- `praxios.planes.limit.unlimited`: standardmäßig deaktiviert
- `praxios.planes.group.<gruppenname>`: Gruppenlimit aus `fleet-limit.groups`
- `praxios.planes.limit.<zahl>`: direktes Zahlenlimit

## 8. Build- und Testnachweis

- `gradlew clean build`: erfolgreich
- `./mvnw clean package -B -ntp`: erfolgreich ohne Java-Compiler-/Shade-Warnungen
- Entpacktes Sourcepaket mit Gradle und Maven unabhängig nachgebaut
- Beide Toolchains reproduzieren jeweils bytegleiche JARs
- Echter Paper-Neustart: `PASS-RESTART`
- Geprüft: PDC-Wiederherstellung, Chunk-Reload, fester Root, Nametag-Höhe, 0-Tick-Idle, 16 Rezeptdefinitionen und weiße Wolle
- Regressionsprüfungen für stabile Modelltransformationen, neutrale Root-/Part-Rotationen, Kantenabfahrt, Rückwärtsgang, Richtungswechsel, Luftbremse und Audio-Persistenz
- Alle vier OGGs auf `OggS`-Header, Mindestgröße, Mono, 44.100 Hz und Länge durch erneute Dekodierung geprüft
- Alle Resourcepack-JSON-Dateien und ZIP-Archive validiert
- Live-JAR-Hash, Plugin-Version, SQLite und `/bp reload` kontrolliert
- Live-Betrieb nach Rollout mit ungefähr 20 TPS ohne BetterPlanes-Task- oder SQLite-Fehler

**Testgrenze:** Der separate synchrone Unload-Aufruf des Verifiers wird von Paper abgelehnt. Der echte Prozessneustart inklusive Chunk-Reload funktioniert. Keine daraus resultierende Plugin-Exception beobachtet.

## 9. Bekannte, akzeptierte Einschränkung

Beim Gas geben kann weiterhin ein leichtes optisches Wackeln auftreten. Alexander hat dieses Verhalten im letzten Livetest als erträglich und die Version als abnahmefähig bestätigt.

**Formulierung für die Öffentlichkeit:**  
`Die Flugmodelle werden laufend weiter optimiert; leichte visuelle Interpolationseffekte beim Beschleunigen können auftreten.`

Nicht behaupten, dass sämtliche Rendering-Effekte vollständig eliminiert sind. Nicht versprechen, dass reines Vanilla-Spigot unterstützt wird.

## 10. Lizenz und Quellen

- **Lizenz:** GNU Affero General Public License, Version 3 oder später (`AGPL-3.0-or-later`)
- `LICENSE` und `NOTICE.txt` sind im Projekt und im Sourcepaket enthalten.
- Das Sourcepaket enthält Java-Quellen, Gradle, Maven Wrapper, Resourcepack und `tools/build_plane_sounds.py`.
- Veröffentlichung von Modifikationen und Netzwerkbetrieb müssen die AGPL-Bedingungen einschließlich Bereitstellung des Corresponding Source beachten.
- Drittkomponenten behalten ihre eigenen Lizenzen; SQLite JDBC und native Bibliotheken sind in `NOTICE.txt` dokumentiert.

## 11. Vorschlag für den SpigotMC-Text

> **PraxiOS: Better Planes** bringt vier unterschiedliche Flugzeugklassen mit echter Steuerung, Stall- und Schwebephysik, Passagiersitzen, Fracht und sicherer Demontage auf deinen Server.
>
> Crafte Bauteile und Flugzeugkits, verbessere deine Maschinen mit Zusatztank, Amphibienfahrwerk, Fallschirm, verstärktem Propeller und Autopilot. Verwalte deine Flotte über den Aviation Hub, teile Zugriffsrechte mit Freunden und nutze das interaktive Rezeptbuch.
>
> Das optionale 32×32-Resourcepack ergänzt passende Items und vier räumliche Kolbenmotor-Sounds. Ohne Resourcepack steht ein dezenter Vanilla-Fallback bereit. Jeder Spieler kann Auto, Custom-Pack, Vanilla oder Stumm wählen.
>
> **Voraussetzungen:** Java 25 und Paper 26.3. Folia-kompatible Abläufe werden unterstützt. Vanilla-Spigot wird nicht offiziell unterstützt.

## 12. Letzte Release-Checkliste für Gemini

- [ ] SpigotMC-Titel und Kurzbeschreibung eingetragen
- [ ] Java 25 und Paper 26.3 als Voraussetzungen genannt
- [ ] Keine Vanilla-Spigot-Kompatibilität versprochen
- [ ] Gesamt-ZIP als Hauptdownload eingestellt
- [ ] Resourcepack separat verlinkt
- [ ] Öffentliches Source-Repository verlinkt
- [ ] AGPL-3.0-or-later ausgewählt
- [ ] Screenshots oder kurze Clips für Gyrocopter, Scout, Floatplane und Cargo hinzugefügt
- [ ] Audio-Umschalter und Vanilla-Fallback erklärt
- [ ] Installation und Upgrade-Hinweise übernommen
- [ ] Akzeptiertes Restwackeln sachlich erwähnt, ohne die Version schlechtzureden
- [ ] Vor Veröffentlichung Hashes der hochgeladenen Dateien mit dieser Liste abgeglichen
