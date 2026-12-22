package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.model.AudioMode;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.PlaneInstance;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.sound.SoundStop;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlaneAudioEngine implements Listener {
    private static final Key ENGINE_START = Key.key("praxios_planes", "engine.start");
    private static final Key ENGINE_LOOP = Key.key("praxios_planes", "engine.loop");
    private static final Key ENGINE_STOP = Key.key("praxios_planes", "engine.stop");
    private static final Key ENGINE_SPUTTER = Key.key("praxios_planes", "engine.sputter");

    private enum Clip { START, LOOP, STOP, SPUTTER }

    private static final class Playback {
        private long nextPulse;
        private int pulseCount;
        private Playback(long nextPulse) { this.nextPulse = nextPulse; }
    }

    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, Playback> playback = new ConcurrentHashMap<>();
    private final Map<UUID, AudioMode> modes = new ConcurrentHashMap<>();
    private final Set<UUID> serverPackLoaded = ConcurrentHashMap.newKeySet();

    public PlaneAudioEngine(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.repository().loadAudioMode(player.getUniqueId()).thenAccept(mode -> plugin.scheduler().runEntity(player, () -> modes.put(player.getUniqueId(), mode), () -> { }));
    }

    @EventHandler
    public void onResourcePack(PlayerResourcePackStatusEvent event) {
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) serverPackLoaded.add(event.getPlayer().getUniqueId());
        else serverPackLoaded.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        serverPackLoaded.remove(event.getPlayer().getUniqueId());
        modes.remove(event.getPlayer().getUniqueId());
    }

    public AudioMode audioMode(Player player) { return modes.getOrDefault(player.getUniqueId(), AudioMode.AUTO); }

    public AudioMode cycle(Player player) {
        AudioMode next = audioMode(player).next();
        modes.put(player.getUniqueId(), next);
        plugin.repository().saveAudioMode(player.getUniqueId(), next);
        player.stopSound(SoundStop.named(ENGINE_LOOP));
        plugin.messages().send(player, "audio-mode-changed", Map.of("mode", next.name()));
        return next;
    }

    public void start(PlaneManager.ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        playback.put(plane.planeUuid(), new Playback(plane.activeTicks() + 16));
        if (!plugin.config().audioEnabled()) return;
        for (Player player : listeners(managed)) {
            if (custom(player)) playCustom(managed, player, Clip.START);
            else if (vanilla(player)) {
                play(managed, player, "block.piston.extend", .45, .7);
                play(managed, player, "block.furnace.fire_crackle", .25, 1.1);
            }
        }
    }

    public void sputter(PlaneManager.ManagedPlane managed) {
        if (!plugin.config().audioEnabled()) return;
        for (Player player : listeners(managed)) {
            if (custom(player)) playCustom(managed, player, Clip.SPUTTER);
            else if (vanilla(player)) play(managed, player, "block.note_block.basedrum", .35, .55);
        }
    }

    public void stop(PlaneManager.ManagedPlane managed) {
        playback.remove(managed.plane().planeUuid());
        for (Player player : listeners(managed)) {
            player.stopSound(SoundStop.named(ENGINE_LOOP));
            if (!plugin.config().audioEnabled()) continue;
            if (custom(player)) playCustom(managed, player, Clip.STOP);
            else if (vanilla(player)) {
                play(managed, player, "block.piston.contract", .40, .6);
                play(managed, player, "block.fire.extinguish", .25, 1.4);
            }
        }
    }

    public void forget(PlaneManager.ManagedPlane managed) {
        playback.remove(managed.plane().planeUuid());
        for (Player player : listeners(managed)) player.stopSound(SoundStop.named(ENGINE_LOOP));
    }

    public void tick(PlaneManager.ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        Playback current = playback.get(plane.planeUuid());
        if (!plane.engineRunning()) { playback.remove(plane.planeUuid()); return; }
        if (current == null) {
            current = new Playback(plane.activeTicks());
            playback.put(plane.planeUuid(), current);
        }
        if (plane.activeTicks() < current.nextPulse || !plugin.config().audioEnabled()) return;
        current.nextPulse = plane.activeTicks() + 12;
        boolean reserveWarning = plane.fuelUnits() <= plane.maxFuelUnits() * .05 && current.pulseCount % 3 == 2;
        current.pulseCount++;
        for (Player player : listeners(managed)) {
            if (custom(player)) playCustom(managed, player, reserveWarning ? Clip.SPUTTER : Clip.LOOP);
            else if (vanilla(player)) {
                double load = load(plane);
                play(managed, player, "block.note_block.basedrum", .28, pitch(plane.planeClass(), load));
                play(managed, player, "entity.phantom.flap", .18, 1.4 + .4 * load);
            }
        }
    }

    private void playCustom(PlaneManager.ManagedPlane managed, Player player, Clip clip) {
        PlaneInstance plane = managed.plane();
        double load = load(plane);
        double pitch = pitch(plane.planeClass(), load);
        double volume = volume(plane.planeClass()) * plugin.config().audioVolumeMultiplier();
        Key key = switch (clip) {
            case START -> ENGINE_START;
            case LOOP -> ENGINE_LOOP;
            case STOP -> ENGINE_STOP;
            case SPUTTER -> ENGINE_SPUTTER;
        };
        player.playSound(Sound.sound(key, Sound.Source.NEUTRAL, (float) volume, (float) pitch), managed.rig().root());
        if (clip == Clip.LOOP && plane.planeClass() == PlaneClass.CARGO_TWIN) {
            player.playSound(Sound.sound(ENGINE_LOOP, Sound.Source.NEUTRAL, (float) (volume * .5), (float) (pitch + .025)), managed.rig().root());
        }
    }

    private double load(PlaneInstance plane) {
        double speedRatio = Math.clamp(Math.abs(plane.speedBps()) / plugin.config().settings(plane.planeClass()).maxSpeedBps(), 0, 1);
        return Math.max(plane.throttle(), speedRatio * .75);
    }

    private static double pitch(PlaneClass type, double load) {
        return switch (type) {
            case GYROCOPTER -> .95 + .50 * load;
            case SCOUT_BIPLANE -> .80 + .52 * load;
            case FLOATPLANE -> .75 + .48 * load;
            case CARGO_TWIN -> .68 + .44 * load;
        };
    }

    private static double volume(PlaneClass type) {
        return switch (type) {
            case GYROCOPTER -> 1.45;
            case SCOUT_BIPLANE -> 1.80;
            case FLOATPLANE -> 1.90;
            case CARGO_TWIN -> 2.30;
        };
    }

    private void play(PlaneManager.ManagedPlane managed, Player player, String key, double volume, double pitch) {
        player.playSound(Sound.sound(Key.key("minecraft", key), Sound.Source.NEUTRAL,
                (float) (volume * plugin.config().audioVolumeMultiplier()), (float) pitch), managed.rig().root());
    }

    private boolean custom(Player player) {
        AudioMode mode = audioMode(player);
        return mode == AudioMode.RESOURCE_PACK || mode == AudioMode.AUTO
                && (serverPackLoaded.contains(player.getUniqueId()) || plugin.config().assumePackInstalled());
    }

    private boolean vanilla(Player player) {
        AudioMode mode = audioMode(player);
        return (mode == AudioMode.AUTO || mode == AudioMode.VANILLA) && plugin.config().vanillaFallbackEnabled();
    }

    private List<Player> listeners(PlaneManager.ManagedPlane managed) {
        ItemDisplay root = managed.rig().root();
        List<Player> result = new ArrayList<>();
        for (Player player : root.getTrackedBy()) {
            if (player.isOnline() && player.getWorld() == root.getWorld() && player.getLocation().distanceSquared(root.getLocation()) <= 48 * 48) result.add(player);
        }
        return result;
    }

    public void shutdown() {
        playback.clear();
        serverPackLoaded.clear();
        modes.clear();
    }
}
