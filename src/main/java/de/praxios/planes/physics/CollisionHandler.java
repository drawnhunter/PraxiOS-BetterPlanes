package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

public final class CollisionHandler {
    public record Movement(Location location, boolean collision, double damage, boolean touchdown) {
        public Movement(Location location, boolean collision, double damage) { this(location, collision, damage, false); }
    }
    private final PraxiOSBetterPlanesPlugin plugin;

    public CollisionHandler(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    public Movement move(PlaneInstance plane, Location current, Location desired) {
        if (current.getWorld() != desired.getWorld()) return new Movement(current, true, 0);
        double speedPerTick = Math.abs(plane.speedBps()) / 20.0;
        boolean hard = speedPerTick >= .32 || Math.abs(desired.getY() - current.getY()) >= .32;
        if (clearVolume(plane, desired)) return new Movement(desired, false, 0);
        if (desired.getY() < current.getY()) {
            Location vertical = current.clone();
            vertical.setY(desired.getY());
            vertical.setYaw(desired.getYaw());
            vertical.setPitch(desired.getPitch());
            if (clearVolume(plane, vertical)) return new Movement(vertical, false, 0);
            Location touchdown = findTouchdown(plane, current, desired);
            if (touchdown != null) {
                double damage = hard ? Math.max(0, (speedPerTick - .25) * 85.0) : 0;
                return new Movement(touchdown, true, damage, true);
            }
        }
        if (plane.onGround() && Math.abs(plane.speedBps()) < 6.0) {
            Location stepped = desired.clone().add(0, plugin.config().maxStepHeight(), 0);
            if (clearVolume(plane, stepped)) return new Movement(stepped, false, 0);
        }
        double damage = hard ? Math.max(0, (speedPerTick - .25) * 85.0) : 0;
        Location stopped = current.clone();
        stopped.setYaw(desired.getYaw());
        stopped.setPitch(desired.getPitch());
        return new Movement(stopped, true, damage);
    }

    private Location findTouchdown(PlaneInstance plane, Location current, Location desired) {
        double distance = current.getY() - desired.getY();
        int steps = Math.max(1, (int) Math.ceil(distance / .05));
        for (int step = 1; step <= steps; step++) {
            Location probe = current.clone();
            probe.setY(current.getY() - distance * step / steps);
            probe.setYaw(desired.getYaw());
            probe.setPitch(desired.getPitch());
            if (clearVolume(plane, probe)) continue;
            double landingY = Math.floor(probe.getY() + .05) + 1.0;
            if (landingY < probe.getY() || landingY > current.getY()) return null;
            Location landing = current.clone();
            landing.setY(landingY);
            landing.setYaw(desired.getYaw());
            landing.setPitch(desired.getPitch());
            return clearVolume(plane, landing) && supported(landing) ? landing : null;
        }
        return null;
    }

    private static boolean supported(Location location) {
        Block under = location.clone().subtract(0, .15, 0).getBlock();
        return under.isSolid() || under.getType() == Material.WATER || location.getBlock().getType() == Material.WATER;
    }

    private boolean clearVolume(PlaneInstance plane, Location location) {
        if (location.getWorld() == null || !location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return false;
        double width;
        double length;
        double height;
        switch (plane.planeClass()) {
            case GYROCOPTER -> { width = 3.6; length = 3.0; height = 1.9; }
            case SCOUT_BIPLANE -> { width = 4.6; length = 4.4; height = 1.8; }
            case FLOATPLANE -> { width = 5.2; length = 4.5; height = 1.8; }
            case CARGO_TWIN -> { width = 6.8; length = 6.4; height = 2.2; }
            default -> throw new IllegalStateException("Unknown plane class");
        }
        if (plane.onGround()) {
            width = Math.min(width, 1.6);
            length = Math.min(length, 2.4);
            height = .65;
        }
        int minX = (int) Math.floor(location.getX() - width / 2);
        int maxX = (int) Math.floor(location.getX() + width / 2);
        int minY = (int) Math.floor(location.getY() + .05);
        int maxY = (int) Math.floor(location.getY() + height);
        int minZ = (int) Math.floor(location.getZ() - length / 2);
        int maxZ = (int) Math.floor(location.getZ() + length / 2);
        boolean waterCapable = plane.planeClass() == PlaneClass.FLOATPLANE || plane.hasModule(UpgradeModule.AMPHIBIOUS_FLOATS);
        for (int x = minX; x <= maxX; x++) for (int y = minY; y <= maxY; y++) for (int z = minZ; z <= maxZ; z++) {
            if (!location.getWorld().isChunkLoaded(x >> 4, z >> 4)) return false;
            Block block = location.getWorld().getBlockAt(x,y,z);
            Material material = block.getType();
            if (material.isAir() || block.isPassable() && !block.isLiquid()) continue;
            if (material == Material.WATER && waterCapable) continue;
            if (material == Material.WATER || material == Material.LAVA || material == Material.FIRE || material == Material.SOUL_FIRE) continue;
            return false;
        }
        return true;
    }

    public void environment(PlaneManager.ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        Location location = plane.root().getLocation();
        Block at = location.getBlock();
        Block under = location.clone().subtract(0,1,0).getBlock();
        Material material = at.getType();
        Material below = under.getType();
        if (material == Material.LAVA || below == Material.LAVA || material == Material.FIRE || material == Material.SOUL_FIRE || below == Material.FIRE) {
            if (plane.hullHealth() > 0) {
                plane.hullHealth(0);
                plane.root().getWorld().playSound(location, Sound.BLOCK_FIRE_EXTINGUISH, .8f, .7f);
            }
            plane.engineRunning(false);
        }
        boolean waterCapable = plane.planeClass() == PlaneClass.FLOATPLANE || plane.hasModule(UpgradeModule.AMPHIBIOUS_FLOATS);
        plane.waterSurfaceY(null);
        if (!waterCapable && (material == Material.WATER || below == Material.WATER && under.getRelative(0,-1,0).getType() == Material.WATER)) {
            if (plane.engineRunning()) {
                plane.engineRunning(false);
                plane.root().getWorld().playSound(location, Sound.BLOCK_FIRE_EXTINGUISH, .8f, 1.4f);
            }
            plane.speedBps(0);
            plane.onGround(true);
            Block surface = at.getType() == Material.WATER ? at : under;
            while (surface.getRelative(0,1,0).getType() == Material.WATER && surface.getY() < location.getWorld().getMaxHeight()) surface = surface.getRelative(0,1,0);
            plane.waterSurfaceY(surface.getY() + 1.0);
        }
        if (plane.hullHealth() <= 0 && plane.activeTicks() % 10 == 0 && (plane.engineRunning() || !plane.onGround())) {
            location.getWorld().spawnParticle(Particle.SMOKE, location.clone().add(0,.7,0), 3, .2,.2,.2, .01);
        }
    }
}
