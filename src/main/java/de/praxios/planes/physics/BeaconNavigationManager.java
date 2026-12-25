package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.model.AirfieldBeacon;
import de.praxios.planes.model.UpgradeModule;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BeaconNavigationManager {
    private record Target(UUID beaconUuid, double startDistance, BossBar bossBar) { }

    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, Target> targets = new ConcurrentHashMap<>();

    public BeaconNavigationManager(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    public boolean setTarget(PlaneManager.ManagedPlane managed, Player player, AirfieldBeacon beacon) {
        if (managed == null || !beacon.active() || !plugin.beacons().visibleTo(player, beacon)
                || managed.rig().root().getWorld() != beacon.location().getWorld()) return false;
        off(managed);
        double distance = horizontalDistance(managed.rig().root().getLocation(), beacon.location());
        BossBar bossBar = BossBar.bossBar(MiniMessage.miniMessage().deserialize("<aqua>📡 " + beacon.name()), 1.0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        bossBar.addViewer(player);
        targets.put(managed.plane().planeUuid(), new Target(beacon.uuid(), distance, bossBar));
        return true;
    }

    public void off(PlaneManager.ManagedPlane managed) {
        if (managed == null) return;
        Target removed = targets.remove(managed.plane().planeUuid());
        if (removed != null) clearViewers(removed.bossBar());
    }

    private static void clearViewers(BossBar bossBar) {
        java.util.List<net.kyori.adventure.bossbar.BossBarViewer> viewers = new java.util.ArrayList<>();
        bossBar.viewers().forEach(viewers::add);
        for (var viewer : viewers) bossBar.removeViewer(net.kyori.adventure.audience.Audience.class.cast(viewer));
    }

    public void onBeaconLost(UUID beaconUuid) {
        AirfieldBeacon beacon = plugin.beacons().byUuid(beaconUuid);
        String name = beacon == null ? "Unbekannt" : beacon.name();
        for (UUID planeId : new ArrayList<>(targets.keySet())) {
            Target target = targets.get(planeId);
            if (target == null || !target.beaconUuid().equals(beaconUuid)) continue;
            PlaneManager.ManagedPlane managed = plugin.planeManager().byPlane(planeId);
            if (managed == null) { targets.remove(planeId); continue; }
            plugin.scheduler().runEntity(managed.rig().root(), () -> {
                off(managed);
                managed.plane().autopilotHeading(false);
                managed.plane().autopilotAltitude(false);
                Player pilot = plugin.planeManager().pilot(managed);
                if (pilot != null) {
                    plugin.messages().actionbar(pilot, plugin.messages().component("beacon.signal-lost", Map.of("name", name)));
                    pilot.playSound(net.kyori.adventure.sound.Sound.sound(net.kyori.adventure.key.Key.key("minecraft", "block.note_block.bass"),
                            net.kyori.adventure.sound.Sound.Source.NEUTRAL, .7f, .6f), pilot);
                }
            }, () -> off(managed));
        }
    }

    public void tick(PlaneManager.ManagedPlane managed, Player pilot) {
        if (pilot == null) { off(managed); return; }
        Target target = targets.get(managed.plane().planeUuid());
        if (target == null) return;
        AirfieldBeacon beacon = plugin.beacons().byUuid(target.beaconUuid());
        if (beacon == null || !beacon.active() || managed.rig().root().getWorld() != beacon.location().getWorld()) {
            onBeaconLost(target.beaconUuid());
            return;
        }
        target.bossBar().addViewer(pilot);
        Location current = managed.rig().root().getLocation();
        double distance = horizontalDistance(current, beacon.location());
        double bearing = bearing(current, beacon.location());
        double targetYaw = (360.0 - bearing) % 360.0;
        double difference = normalizeAngle(targetYaw - managed.plane().yaw());
        String hint = difference > 8 ? "◀ Links +" + Math.round(difference) + "°" : difference < -8 ? "Rechts +" + Math.round(-difference) + "° ▶" : "✦ Auf Kurs ✦";
        String text = "📡 " + beacon.name() + "  |  " + Math.round(distance) + " m  |  Kurs: " + Math.round(bearing) + "° " + compass(bearing) + "  " + hint;
        target.bossBar().name(MiniMessage.miniMessage().deserialize(text));
        target.bossBar().color(Math.abs(difference) > 20 ? BossBar.Color.YELLOW : BossBar.Color.BLUE);
        target.bossBar().progress(target.startDistance() <= 0 ? 1.0f : (float) Math.clamp(1.0 - distance / target.startDistance(), 0, 1));

        if (managed.plane().autopilotHeading() && managed.plane().hasModule(UpgradeModule.AUTOPILOT_STABILIZER) && distance > plugin.config().autopilotHandoverRadius()) {
            float adjustedYaw = managed.plane().yaw() + (float) Math.clamp(difference, -1.2, 1.2);
            managed.plane().yaw(adjustedYaw);
            managed.plane().autopilotYaw(adjustedYaw);
            managed.plane().roll((float) Math.clamp(difference * .15, -12, 12));
        }
        if (managed.plane().autopilotHeading() && distance <= plugin.config().autopilotHandoverRadius()) {
            managed.plane().autopilotHeading(false);
            managed.plane().autopilotAltitude(false);
            plugin.messages().actionbar(pilot, plugin.messages().component("beacon.handover", Map.of("name", beacon.name())));
            managed.rig().root().getWorld().playSound(managed.rig().root().getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, .7f, 1.2f);
            managed.rig().root().getWorld().playSound(managed.rig().root().getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, .7f, 1.8f);
        }
    }

    public void onQuit(Player player) {
        for (PlaneManager.ManagedPlane managed : plugin.planeManager().loadedPlanes()) {
            if (plugin.planeManager().pilot(managed) == player) off(managed);
        }
    }

    public void shutdown() {
        for (Target target : targets.values()) clearViewers(target.bossBar());
        targets.clear();
    }

    public static double horizontalDistance(Location from, Location to) {
        double x = to.getX() - from.getX();
        double z = to.getZ() - from.getZ();
        return Math.sqrt(x * x + z * z);
    }

    public static double bearing(Location from, Location to) {
        return (Math.toDegrees(Math.atan2(to.getX() - from.getX(), -(to.getZ() - from.getZ()))) + 360) % 360;
    }

    public static String compass(double bearing) {
        int index = Math.floorMod(Math.round(bearing / 45), 8);
        return new String[]{"N", "NO", "O", "SO", "S", "SW", "W", "NW"}[index];
    }

    private static double normalizeAngle(double degrees) { return (degrees + 540) % 360 - 180; }
}
