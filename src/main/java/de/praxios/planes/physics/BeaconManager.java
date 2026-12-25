package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.scheduler.ScheduledTaskHandle;
import de.praxios.planes.model.AirfieldBeacon;
import de.praxios.planes.model.BeaconCategory;
import de.praxios.planes.model.BeaconVisibility;
import de.praxios.planes.storage.PlanePdcKeys;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Vibration;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Piston;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BeaconManager {
    public record BlockKey(String world, int x, int y, int z) {
        public static BlockKey of(Location location) { return new BlockKey(location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ()); }
    }

    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, AirfieldBeacon> beacons = new ConcurrentHashMap<>();
    private final Map<BlockKey, UUID> blocks = new ConcurrentHashMap<>();
    private final Map<UUID, ItemDisplay> dishes = new ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTaskHandle> waveTasks = new ConcurrentHashMap<>();

    public BeaconManager(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    public void initialize() {
        plugin.repository().loadBeacons().thenAccept(loaded -> {
            for (AirfieldBeacon beacon : loaded) {
                register(beacon);
                Location location = beacon.location();
                if (location.getWorld() != null) plugin.scheduler().runRegion(location, () -> refresh(beacon.uuid()));
            }
        });
    }

    public AirfieldBeacon create(Player owner, Location location) {
        UUID id = UUID.randomUUID();
        float yaw = Math.round(owner.getLocation().getYaw() / 45.0f) * 45.0f;
        AirfieldBeacon beacon = new AirfieldBeacon(id, owner.getUniqueId(), owner.getName(), "Funkfeuer #" + id.toString().substring(0, 8),
                BeaconCategory.RUNWAY, BeaconVisibility.PRIVATE, location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ(),
                yaw, false, System.currentTimeMillis());
        register(beacon);
        spawnDish(beacon);
        plugin.repository().saveBeacon(beacon);
        return beacon;
    }

    public void update(AirfieldBeacon beacon) {
        register(beacon);
        applyDisplay(beacon);
        plugin.repository().saveBeacon(beacon);
    }

    public AirfieldBeacon setActive(UUID id, boolean active) {
        AirfieldBeacon beacon = beacons.get(id);
        if (beacon == null) return null;
        AirfieldBeacon updated = beacon.withActive(active);
        update(updated);
        return updated;
    }

    public void refresh(UUID id) {
        AirfieldBeacon beacon = beacons.get(id);
        if (beacon == null) return;
        Location location = beacon.location();
        if (location.getWorld() == null || !location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
        boolean extended = location.getBlock().getBlockData() instanceof Piston piston && piston.isExtended();
        if (extended != beacon.active()) beacon = beacon.withActive(extended);
        register(beacon);
        applyDisplay(beacon);
        plugin.repository().saveBeacon(beacon);
    }

    public AirfieldBeacon remove(UUID id) {
        AirfieldBeacon beacon = beacons.remove(id);
        if (beacon != null) {
            blocks.remove(BlockKey.of(beacon.location()));
            plugin.navigation().onBeaconLost(id);
        }
        stopWave(id);
        ItemDisplay dish = dishes.remove(id);
        if (dish != null && dish.isValid()) dish.remove();
        plugin.repository().deleteBeacon(id);
        return beacon;
    }

    public AirfieldBeacon byUuid(UUID id) { return beacons.get(id); }

    public AirfieldBeacon byBlock(Block block) {
        UUID id = blocks.get(BlockKey.of(block.getLocation()));
        if (id == null && block.getType() == Material.PISTON_HEAD) id = blocks.get(BlockKey.of(block.getLocation().subtract(0, 1, 0)));
        return id == null ? null : beacons.get(id);
    }

    public void unloadChunk(Chunk chunk) {
        for (AirfieldBeacon beacon : beacons.values()) {
            if (beacon.worldName().equals(chunk.getWorld().getName()) && beacon.blockX() >> 4 == chunk.getX() && beacon.blockZ() >> 4 == chunk.getZ()) {
                stopWave(beacon.uuid());
                dishes.remove(beacon.uuid());
            }
        }
    }

    public AirfieldBeacon byDish(ItemDisplay display) {
        String value = display.getPersistentDataContainer().get(plugin.pdcKeys().beaconUuid, PersistentDataType.STRING);
        if (value == null) return null;
        try { return beacons.get(UUID.fromString(value)); }
        catch (IllegalArgumentException exception) { return null; }
    }

    public boolean canConfigure(Player player, AirfieldBeacon beacon) {
        return beacon != null && (beacon.ownerUuid().equals(player.getUniqueId()) || player.hasPermission("praxios.planes.admin"));
    }

    public boolean visibleTo(Player player, AirfieldBeacon beacon) {
        if (beacon == null) return false;
        if (canConfigure(player, beacon) || beacon.visibility() == BeaconVisibility.PUBLIC) return true;
        return beacon.visibility() == BeaconVisibility.SHARED && plugin.hooks().claims().canClanAccess(player, beacon.location());
    }

    public Collection<AirfieldBeacon> all() { return List.copyOf(beacons.values()); }

    public void loadChunk(Chunk chunk) {
        for (AirfieldBeacon beacon : beacons.values()) {
            if (!beacon.worldName().equals(chunk.getWorld().getName()) || beacon.blockX() >> 4 != chunk.getX() || beacon.blockZ() >> 4 != chunk.getZ()) continue;
            healDishDuplicates(chunk, beacon);
            refresh(beacon.uuid());
        }
    }

    private void healDishDuplicates(Chunk chunk, AirfieldBeacon beacon) {
        List<ItemDisplay> found = new ArrayList<>();
        for (var entity : chunk.getEntities()) {
            if (!(entity instanceof ItemDisplay display)) continue;
            String role = display.getPersistentDataContainer().get(plugin.pdcKeys().entityRole, PersistentDataType.STRING);
            String id = display.getPersistentDataContainer().get(plugin.pdcKeys().beaconUuid, PersistentDataType.STRING);
            if (PlanePdcKeys.EntityRole.BEACON_DISH.name().equals(role) && beacon.uuid().toString().equals(id)) found.add(display);
        }
        ItemDisplay current = dishes.get(beacon.uuid());
        if (current != null && current.isValid() && !found.contains(current)) found.add(current);
        found.sort(java.util.Comparator.comparing(ItemDisplay::getUniqueId));
        for (int i = 1; i < found.size(); i++) found.get(i).remove();
        if (!found.isEmpty()) dishes.put(beacon.uuid(), found.getFirst());
        stopWave(beacon.uuid());
        applyDisplay(beacon);
    }

    private void register(AirfieldBeacon beacon) {
        beacons.put(beacon.uuid(), beacon);
        blocks.put(BlockKey.of(beacon.location()), beacon.uuid());
    }

    private void spawnDish(AirfieldBeacon beacon) {
        dishes.computeIfAbsent(beacon.uuid(), ignored -> {
            Location location = beacon.location();
            if (location.getWorld() == null || !location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return null;
            return location.getWorld().spawn(displayLocation(beacon), ItemDisplay.class, display -> {
                display.setPersistent(true);
                display.setInvulnerable(true);
                display.setGravity(false);
                display.setBillboard(Display.Billboard.FIXED);
                display.setRotation(0, 0);
                display.setTeleportDuration(4);
                display.getPersistentDataContainer().set(plugin.pdcKeys().entityRole, PersistentDataType.STRING, PlanePdcKeys.EntityRole.BEACON_DISH.name());
                display.getPersistentDataContainer().set(plugin.pdcKeys().beaconUuid, PersistentDataType.STRING, beacon.uuid().toString());
            });
        });
    }

    private void applyDisplay(AirfieldBeacon beacon) {
        spawnDish(beacon);
        ItemDisplay display = dishes.get(beacon.uuid());
        if (display == null || !display.isValid()) {
            stopWave(beacon.uuid());
            return;
        }
        ItemStack item = ItemStack.of(Material.IRON_TRAPDOOR);
        String model = beacon.active() ? "SATELLITE_DISH_ON" : "SATELLITE_DISH_OFF";
        var meta = item.getItemMeta();
        var component = meta.getCustomModelDataComponent();
        component.setStrings(List.of(plugin.config().modelKey(model)));
        component.setFloats(List.of(plugin.config().modelId(model)));
        meta.setCustomModelDataComponent(component);
        item.setItemMeta(meta);
        display.setItemStack(item);
        display.setBrightness(beacon.active() ? new Display.Brightness(12, 15) : null);
        float scale = beacon.active() ? .90f : .82f;
        float pitch = beacon.active() ? -35.0f : 0.0f;
        Quaternionf rotation = new Quaternionf().rotateY((float) Math.toRadians(-beacon.dishYaw())).rotateX((float) Math.toRadians(pitch));
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(4);
        display.setTransformation(new Transformation(new Vector3f(), rotation, new Vector3f(scale, scale, scale), new Quaternionf()));
        display.teleport(displayLocation(beacon));
        syncWaveTask(beacon, display);
    }

    private void syncWaveTask(AirfieldBeacon beacon, ItemDisplay display) {
        if (!beacon.active() || !plugin.config().radioWaveEffects()) {
            stopWave(beacon.uuid());
            return;
        }
        waveTasks.computeIfAbsent(beacon.uuid(), id -> plugin.scheduler().repeatEntity(display, () -> emitWave(id, display), 40, () -> waveTasks.remove(id)));
    }

    private void emitWave(UUID id, ItemDisplay display) {
        AirfieldBeacon beacon = beacons.get(id);
        if (beacon == null || !beacon.active() || !display.isValid() || !plugin.config().radioWaveEffects()) {
            stopWave(id);
            return;
        }
        int direction = Math.floorMod(display.getTicksLived() / 40, 4);
        double dx = direction == 0 ? 2.5 : direction == 2 ? -2.5 : 0;
        double dz = direction == 1 ? 2.5 : direction == 3 ? -2.5 : 0;
        Location origin = display.getLocation().add(0, .35, 0);
        Location destination = origin.clone().add(dx, .1, dz);
        var vibration = new Vibration(new Vibration.Destination.BlockDestination(destination), 40);
        origin.getWorld().spawnParticle(Particle.VIBRATION, origin, 1, vibration);
    }

    private void stopWave(UUID id) {
        ScheduledTaskHandle task = waveTasks.remove(id);
        if (task != null) task.cancel();
    }

    private static Location displayLocation(AirfieldBeacon beacon) {
        return beacon.location().add(.5, beacon.active() ? 2.03 : 1.03, .5);
    }

    public void shutdown() {
        for (ScheduledTaskHandle task : waveTasks.values()) task.cancel();
        waveTasks.clear();
        beacons.clear();
        blocks.clear();
        dishes.clear();
    }
}
