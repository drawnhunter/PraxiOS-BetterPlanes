package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.config.ConfigManager;
import de.praxios.planes.model.ControlProfile;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.Map;

public final class FlightPhysicsEngine {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final PlaneManager manager;
    private final CollisionHandler collisions;

    public FlightPhysicsEngine(PraxiOSBetterPlanesPlugin plugin, PlaneManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        this.collisions = new CollisionHandler(plugin);
    }

    public void ensureActive(PlaneManager.ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        if (plane.activeTask() != null && !plane.activeTask().isCancelled() || plane.root() == null || !plane.root().isValid()) return;
        plane.activeTask(plugin.scheduler().repeatEntity(plane.root(), () -> tick(managed), 1, plane::stopTask));
    }

    public void toggleAutopilot(PlaneManager.ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        if (plane.onGround() || !plane.hasModule(UpgradeModule.AUTOPILOT_STABILIZER)) return;
        boolean enable = !plane.autopilotHeading() && !plane.autopilotAltitude();
        plane.autopilotHeading(enable);
        plane.autopilotAltitude(enable);
        plane.autopilotYaw(plane.yaw());
        plane.autopilotY(plane.root().getLocation().getY());
    }

    private void tick(PlaneManager.ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        if (plane.root() == null || !plane.root().isValid()) { plane.stopTask(); return; }
        Player pilot = manager.pilot(managed);
        ControlProfile currentProfile = pilot == null ? ControlProfile.COMFORT : manager.controlProfile(pilot);
        boolean initialBrake = isBraking(pilot, currentProfile);
        if (!plane.engineRunning() && plane.onGround() && !initialBrake) { plane.stopTask(); return; }
        if (plane.teleportPending()) return;
        plane.activeTicks(plane.activeTicks() + 1);
        if (pilot == null) {
            plane.targetThrottle(0);
            plane.throttle(0);
            plane.autopilotHeading(false);
            plane.autopilotAltitude(false);
            if (!plane.onGround()) plane.unmannedDescent(true);
            else if (plane.unmannedDescent()) {
                manager.stopEngine(managed);
                plane.unmannedDescent(false);
                plane.stopTask();
                return;
            }
        } else {
            plane.noPilotTicks(0);
            plane.unmannedDescent(false);
        }

        Location current = plane.root().getLocation();
        if (current.getWorld() == null || !current.getWorld().isChunkLoaded(current.getBlockX() >> 4, current.getBlockZ() >> 4)) return;
        collisions.environment(managed);
        updateGrounded(plane, current);
        ConfigManager.ClassSettings settings = plugin.config().settings(plane.planeClass());
        org.bukkit.Input input = pilot == null ? null : pilot.getCurrentInput();
        boolean forward = input != null && input.isForward();
        boolean backward = input != null && input.isBackward();
        boolean left = input != null && input.isLeft();
        boolean right = input != null && input.isRight();
        boolean jump = input != null && input.isJump();
        boolean sprint = input != null && input.isSprint();
        ControlProfile profile = currentProfile;
        boolean throttleInput = profile == ControlProfile.PILOT ? sprint : forward;
        boolean brakeInput = profile == ControlProfile.PILOT ? jump : backward;
        boolean combinedAutopilotInput = profile == ControlProfile.PILOT && jump && sprint;
        boolean pitchUp = !combinedAutopilotInput && (profile == ControlProfile.PILOT ? forward : jump);
        boolean pitchDown = !combinedAutopilotInput && (profile == ControlProfile.PILOT ? backward : sprint);

        if (left || right) plane.autopilotHeading(false);
        if (pitchUp || pitchDown) plane.autopilotAltitude(false);
        updateSteering(plane, settings, pilot, profile, forward, backward, left, right, jump, sprint, current.getY());
        updateThrottleAndSpeed(plane, settings, throttleInput, brakeInput, current);

        if (!plane.engineRunning() && !plane.onGround() && !brakeInput) {
            double glide = settings.minTakeoffSpeedBps() * .55;
            plane.speedBps(approach(plane.speedBps(), glide, plugin.config().speedResponse()));
        }
        if (!plane.onGround() && plane.planeClass() != PlaneClass.GYROCOPTER && plane.throttle() < .02 && plane.pitch() >= 0) {
            plane.speedBps(plane.speedBps() * .982);
        }
        if (pilot == null && !plane.onGround()) plane.speedBps(plane.speedBps() * .92);
        double speedBpt = plane.speedBps() / 20.0;
        Vector direction = direction(plane.yaw());
        double horizontal = speedBpt;
        double vertical;
        if (plane.onGround()) vertical = 0;
        else if (pilot == null) vertical = plane.planeClass() == PlaneClass.GYROCOPTER ? -.40 : -.60;
        else if (plane.planeClass() != PlaneClass.GYROCOPTER) {
            double liftRatio = Math.clamp(Math.abs(plane.speedBps()) / settings.minTakeoffSpeedBps(), 0.0, 1.0);
            vertical = -Math.sin(Math.toRadians(plane.pitch())) * horizontal * liftRatio - (1 - liftRatio) * .65;
        } else if (!plane.engineRunning()) vertical = -Math.abs(horizontal) / 7.0;
        else vertical = -Math.sin(Math.toRadians(plane.pitch())) * horizontal;
        if (!plane.onGround() && profile == ControlProfile.COMFORT && pilot != null) {
            double controlVertical = (jump ? .025 : 0) - (sprint ? .025 : 0);
            vertical += controlVertical * (plane.hasModule(UpgradeModule.REINFORCED_PROPELLER) ? 1.2 : 1.0);
        }
        if (pilot != null && !plane.onGround() && plane.autopilotAltitude()) vertical = Math.clamp((plane.autopilotY() - current.getY()) * .08, -.15, .15);
        if (pilot != null && !plane.onGround() && plane.autopilotHeading()) plane.yaw(plane.autopilotYaw());

        double chunkFactor = chunkFactor(current, direction, horizontal, plane);
        horizontal *= chunkFactor;
        Location desired = current.clone().add(direction.getX() * horizontal, vertical, direction.getZ() * horizontal);
        if (plane.waterSurfaceY() != null) desired.setY(plane.waterSurfaceY());
        desired.setYaw(plane.yaw()); desired.setPitch(plane.pitch());
        double maxY = Math.min(settings.maxAltitudeY(), current.getWorld().getMaxHeight() - 2.0);
        if (desired.getY() > maxY) desired.setY(maxY);
        if (!plane.onGround() && plane.pitch() < 0 && current.getY() >= settings.maxAltitudeY() - 12) {
            double remaining = Math.clamp((settings.maxAltitudeY() - current.getY()) / 12.0, 0, 1);
            plane.pitch((float) (plane.pitch() * remaining));
        }

        CollisionHandler.Movement movement = collisions.move(plane, current, desired);
        if (movement.touchdown()) {
            plane.onGround(true);
            plane.pitch(0);
            plane.roll(0);
        }
        if (movement.collision()) {
            plane.speedBps(0);
            if (movement.damage() > 0) {
                plane.hullHealth(plane.hullHealth() - movement.damage());
                manager.stopEngine(managed);
                manager.audit(managed, pilot == null ? "SYSTEM" : pilot.getName(), "COLLISION_" + Math.round(movement.damage()));
            }
        }
        if (plane.fuelUnits() <= 0 && plane.engineRunning()) manager.stopEngine(managed);
        if (plane.engineRunning()) {
            double effectiveThrottle = plane.throttle();
            if (!plane.onGround() && plane.planeClass() == PlaneClass.GYROCOPTER) effectiveThrottle = Math.max(.20, effectiveThrottle);
            double used = settings.fuelPerSec() * effectiveThrottle / 20.0;
            if (used > 0) plane.fuelUnits(Math.max(0, plane.fuelUnits() - used));
        }
        if (plane.activeTicks() % 4 == 0) {
            manager.autoRefuel(managed);
            plugin.navigation().tick(managed, pilot);
            if (pilot != null) sendHud(pilot, plane, settings);
        }
        plugin.audio().tick(managed);
        plane.propellerAngle((float) ((plane.propellerAngle() + (plane.engineRunning() ? .25f + plane.throttle() * .55f : .03f)) % ((float) Math.PI * 2)));
        managed.rig().apply(plane);
        plane.teleportPending(true);
        managed.rig().teleport(movement.location(), plane, plugin.scheduler(), () -> {
            plane.teleportPending(false);
            updateGrounded(plane, movement.location());
            if (!plane.engineRunning() && plane.onGround() && !isBraking(pilot, currentProfile)) plane.stopTask();
        });
        if (plane.activeTicks() % 20 == 0) plugin.pdcSerializer().writeRoot(plane, plane.root());
        if (plane.activeTicks() % 100 == 0) plugin.repository().savePlane(plane, false);
    }

    private void updateSteering(PlaneInstance plane, ConfigManager.ClassSettings settings, Player pilot, ControlProfile profile,
                                boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean sprint, double y) {
        boolean combinedAutopilotInput = profile == ControlProfile.PILOT && jump && sprint;
        boolean pullUp = !combinedAutopilotInput && (profile == ControlProfile.PILOT ? forward : jump);
        if (plane.onGround()) {
            plane.roll(0); plane.pitch(0);
            if (Math.abs(plane.speedBps()) / 20 > .02) {
                if (left) plane.yaw(plane.yaw() - (float) settings.turnRateDegPerTick());
                if (right) plane.yaw(plane.yaw() + (float) settings.turnRateDegPerTick());
            }
            boolean takeoff = pilot != null && plane.engineRunning() && Math.abs(plane.speedBps()) >= settings.minTakeoffSpeedBps() && pullUp;
            if (takeoff) {
                plane.onGround(false);
                plane.pitch(-12);
            } else return;
        }
        float turn = (float) settings.turnRateDegPerTick();
        if (left) plane.yaw(plane.yaw() - turn);
        if (right) plane.yaw(plane.yaw() + turn);
        float targetRoll = left ? -(float) settings.maxRollDeg() : right ? (float) settings.maxRollDeg() : 0;
        plane.roll((float) approach(plane.roll(), targetRoll, .12));
        boolean pushDown = !combinedAutopilotInput && (profile == ControlProfile.PILOT ? backward : sprint);
        float targetPitch = pullUp ? -22 : pushDown ? 22 : 0;
        if (!plane.onGround() && plane.planeClass() != PlaneClass.GYROCOPTER && Math.abs(plane.speedBps()) < settings.minTakeoffSpeedBps()) {
            targetPitch = Math.max(18, targetPitch);
        }
        if (y >= settings.maxAltitudeY() - 12 && targetPitch < 0) {
            float factor = (float) Math.clamp((settings.maxAltitudeY() - y) / 12.0, 0, 1);
            targetPitch *= factor;
        }
        plane.pitch((float) approach(plane.pitch(), targetPitch, .12));
    }

    private void updateThrottleAndSpeed(PlaneInstance plane, ConfigManager.ClassSettings settings, boolean throttleInput, boolean brakeInput, Location location) {
        double maxSpeed = settings.maxSpeedBps() * (plane.hasModule(UpgradeModule.REINFORCED_PROPELLER) ? 1.15 : 1.0);
        double acceleration = plugin.config().speedResponse();
        if (plane.onGround()) {
            Block under = location.clone().subtract(0.0, 0.15, 0.0).getBlock();
            if (under.isPassable() || Tag.WOOL_CARPETS.isTagged(under.getType())) under = under.getRelative(BlockFace.DOWN);
            double accelFactor = plugin.config().surfaceMultiplier(under.getType());
            if (under.getType() == Material.WATER && (plane.planeClass() == PlaneClass.FLOATPLANE || plane.hasModule(UpgradeModule.AMPHIBIOUS_FLOATS))) accelFactor = plugin.config().waterMultiplier();
            if (accelFactor == 1.0 && location.getWorld().hasStorm()) accelFactor = plugin.config().rainMultiplier();
            acceleration *= accelFactor;
        }
        if (brakeInput) {
            plane.targetThrottle(0);
            plane.throttle(approach(plane.throttle(), 0, plugin.config().throttleResponse()));
            if (plane.speedBps() > 0) {
                plane.speedBps(approach(plane.speedBps(), 0, plugin.config().brakeResponse()));
                if (Math.abs(plane.speedBps()) < .05) plane.speedBps(0);
                plane.reverseTicks(0);
            } else if (plane.onGround()) {
                plane.reverseTicks(plane.reverseTicks() + 1);
                if (plane.reverseTicks() >= plugin.config().reverseDelay()) {
                    double reverse = plane.engineRunning() ? plugin.config().poweredReverse() : plugin.config().manualReverse();
                    plane.speedBps(reverse);
                    plane.targetThrottle(plane.engineRunning() ? .25 : 0);
                    plane.throttle(plane.engineRunning() ? .25 : 0);
                }
            } else plane.reverseTicks(0);
            return;
        }
        plane.reverseTicks(0);
        plane.targetThrottle(plane.engineRunning() && throttleInput ? 1 : 0);
        plane.throttle(approach(plane.throttle(), plane.targetThrottle(), plugin.config().throttleResponse()));
        double target = plane.throttle() * maxSpeed;
        if (plane.speedBps() < 0) {
            double slowed = approach(plane.speedBps(), 0, plugin.config().brakeResponse());
            plane.speedBps(Math.abs(slowed) < .05 ? 0 : slowed);
        } else plane.speedBps(approach(plane.speedBps(), target, acceleration));
        if (!plane.onGround() && plane.engineRunning() && Math.abs(plane.speedBps()) >= settings.minTakeoffSpeedBps() && plane.pitch() < 0) plane.onGround(false);
    }

    private void updateGrounded(PlaneInstance plane, Location location) {
        Vector forward = direction(plane.yaw());
        Location front = location.clone().add(forward.getX() * .85, 0, forward.getZ() * .85);
        Location rear = location.clone().subtract(forward.getX() * .85, 0, forward.getZ() * .85);
        plane.onGround(supported(location) || supported(front) || supported(rear));
        if (plane.onGround()) { plane.roll(0); if (Math.abs(plane.speedBps()) < settingsMinimum(plane)) plane.pitch(0); }
    }

    private static boolean supported(Location location) {
        Block under = location.clone().subtract(0, .15, 0).getBlock();
        return under.isSolid() || under.getType() == Material.WATER || location.getBlock().getType() == Material.WATER;
    }

    private double settingsMinimum(PlaneInstance plane) { return plugin.config().settings(plane.planeClass()).minTakeoffSpeedBps(); }

    private double chunkFactor(Location current, Vector direction, double horizontal, PlaneInstance plane) {
        if (horizontal <= 0) return 1;
        var world = current.getWorld();
        boolean hard = !chunkAhead(world, current, direction, 16);
        if (hard) {
            long now = System.currentTimeMillis();
            if (now - plane.lastChunkRequest() >= plugin.config().chunkLoadCooldown() * 50) {
                plane.lastChunkRequest(now);
                Location ahead = current.clone().add(direction.clone().multiply(16));
                world.getChunkAtAsync(ahead.getBlockX() >> 4, ahead.getBlockZ() >> 4);
            }
            return 0;
        }
        if (!chunkAhead(world, current, direction, 32) || !chunkAhead(world, current, direction, 48)) return plugin.config().softSpeedFactor();
        return 1;
    }

    private static boolean chunkAhead(org.bukkit.World world, Location current, Vector direction, int distance) {
        Location ahead = current.clone().add(direction.clone().multiply(distance));
        return world.isChunkLoaded(ahead.getBlockX() >> 4, ahead.getBlockZ() >> 4);
    }

    private static Vector direction(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vector(-Math.sin(radians), 0, Math.cos(radians)).normalize();
    }

    private static boolean isBraking(Player pilot, ControlProfile profile) {
        if (pilot == null) return false;
        org.bukkit.Input input = pilot.getCurrentInput();
        return profile == ControlProfile.PILOT ? input.isJump() : input.isBackward();
    }

    private static double approach(double current, double target, double response) { return current + (target - current) * response; }

    private void sendHud(Player player, PlaneInstance plane, ConfigManager.ClassSettings settings) {
        String autopilot = plane.autopilotHeading() || plane.autopilotAltitude() ? " <aqua>[AUTO]" : "";
        String compass = compass(plane.yaw());
        String hud = "<gold>⚙ <white>" + Math.round(plane.throttle() * 100) + "%  <dark_gray>|  <aqua>💨 <white>"
                + String.format(Locale.ROOT, "%.1f", plane.speedBps()) + " B/s  <dark_gray>|  <green>⛰ <white>Y:"
                + Math.round(plane.root().getLocation().getY()) + "  <dark_gray>|  <yellow>⛽ <white>"
                + percent(plane.fuelUnits(), plane.maxFuelUnits()) + "% (" + Math.round(plane.fuelUnits()) + ")  <dark_gray>|  <red>♥ <white>"
                + percent(plane.hullHealth(), plane.maxHullHealth()) + "%  <dark_gray>|  <gray>🧭 " + compass + autopilot
                + (plane.root().getLocation().getY() >= settings.maxAltitudeY() - 12 ? " <red>[ALTITUDE LIMIT]" : "");
        player.sendActionBar(MiniMessage.miniMessage().deserialize(hud));
    }

    private static int percent(double value, double max) { return (int) Math.round(value / max * 100); }
    private static String compass(float yaw) {
        int index = Math.floorMod(Math.round(yaw / 45f), 8);
        return new String[]{"S", "SW", "W", "NW", "N", "NE", "E", "SE"}[index];
    }
}
