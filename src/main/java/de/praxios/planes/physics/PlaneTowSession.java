package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.scheduler.ScheduledTaskHandle;
import de.praxios.planes.model.PlaneInstance;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.UUID;

public final class PlaneTowSession {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final PlaneManager manager;
    private final PlaneManager.ManagedPlane managed;
    private final UUID playerId;
    private final CollisionHandler collisions;
    private ScheduledTaskHandle task;
    private int ticks;
    private boolean stopped;

    public PlaneTowSession(PraxiOSBetterPlanesPlugin plugin, PlaneManager manager, PlaneManager.ManagedPlane managed, Player player) {
        this.plugin = plugin;
        this.manager = manager;
        this.managed = managed;
        this.playerId = player.getUniqueId();
        this.collisions = new CollisionHandler(plugin);
    }

    public void start() {
        if (task != null) return;
        PlaneInstance plane = managed.plane();
        task = plugin.scheduler().repeatEntity(plane.root(), this::tick, 2, this::stop);
        plugin.messages().send(plugin.getServer().getPlayer(playerId), "tow-started");
    }

    private void tick() {
        if (stopped) return;
        Player player = plugin.getServer().getPlayer(playerId);
        PlaneInstance plane = managed.plane();
        if (player == null || !player.isOnline() || plane.engineRunning() || !manager.allSeatsEmpty(managed)
                || player.getVehicle() != null && !(player.getVehicle() instanceof Boat)) {
            manager.stopTow(managed); return;
        }
        Location root = plane.root().getLocation();
        Location target = player.getLocation();
        if (root.getWorld() != target.getWorld()) { manager.stopTow(managed); return; }
        double distanceSquared = root.distanceSquared(target);
        if (distanceSquared > 14 * 14) { manager.stopTow(managed); return; }
        if (distanceSquared > 3 * 3 && !plane.teleportPending()) {
            double distance = Math.sqrt(distanceSquared);
            double speed = Math.min(6, Math.max(.5, (distance - 3) * .65));
            Vector direction = target.toVector().subtract(root.toVector()).setY(0).normalize();
            Location desired = root.clone().add(direction.clone().multiply(speed / 10.0));
            double targetY = target.getY();
            desired.setY(root.getY() + Math.clamp(targetY - root.getY(), -.15, .15));
            float yaw = (float) Math.toDegrees(Math.atan2(-direction.getX(), direction.getZ()));
            plane.yaw(yaw); plane.pitch(0); plane.roll(0); plane.speedBps(speed); plane.onGround(true);
            desired.setYaw(yaw); desired.setPitch(0);
            CollisionHandler.Movement movement = collisions.move(plane, root, desired);
            plane.speedBps(0);
            plane.teleportPending(true);
            managed.rig().apply(plane);
            managed.rig().teleport(movement.location(), plane, plugin.scheduler(), () -> plane.teleportPending(false));
        }
        if (ticks++ % 4 == 0) drawStrap(root, target);
        if (ticks % 40 == 0) plugin.pdcSerializer().writeRoot(plane, plane.root());
    }

    private static void drawStrap(Location from, Location to) {
        if (from.getWorld() != to.getWorld()) return;
        Vector start = from.clone().add(0,.5,0).toVector();
        Vector end = to.clone().add(0,.8,0).toVector();
        int points = Math.min(20, Math.max(3, (int) Math.ceil(start.distance(end))));
        for (int i = 0; i <= points; i++) {
            double fraction = i / (double) points;
            Vector point = start.clone().multiply(1 - fraction).add(end.clone().multiply(fraction));
            from.getWorld().spawnParticle(Particle.END_ROD, point.getX(), point.getY(), point.getZ(), 1, 0,0,0, 0);
        }
    }

    public void stop() {
        if (stopped) return;
        stopped = true;
        if (task != null) task.cancel();
        task = null;
        managed.plane().speedBps(0);
        managed.plane().teleportPending(false);
        Player player = plugin.getServer().getPlayer(playerId);
        if (player != null) plugin.messages().send(player, "tow-stopped");
    }

    public UUID playerId() { return playerId; }
}
