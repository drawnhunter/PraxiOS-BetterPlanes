package de.praxios.planes.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;

import java.util.UUID;

public record AirfieldBeacon(UUID uuid, UUID ownerUuid, String ownerName, String name, BeaconCategory category,
                             BeaconVisibility visibility, String worldName, int blockX, int blockY, int blockZ,
                             float dishYaw, boolean active, long createdAt) {
    public Location location() { return new Location(Bukkit.getWorld(worldName), blockX, blockY, blockZ); }
    public AirfieldBeacon withActive(boolean value) { return new AirfieldBeacon(uuid, ownerUuid, ownerName, name, category, visibility, worldName, blockX, blockY, blockZ, dishYaw, value, createdAt); }
    public AirfieldBeacon withName(String value) { return new AirfieldBeacon(uuid, ownerUuid, ownerName, value, category, visibility, worldName, blockX, blockY, blockZ, dishYaw, active, createdAt); }
    public AirfieldBeacon withCategory(BeaconCategory value) { return new AirfieldBeacon(uuid, ownerUuid, ownerName, name, value, visibility, worldName, blockX, blockY, blockZ, dishYaw, active, createdAt); }
    public AirfieldBeacon withVisibility(BeaconVisibility value) { return new AirfieldBeacon(uuid, ownerUuid, ownerName, name, category, value, worldName, blockX, blockY, blockZ, dishYaw, active, createdAt); }
    public AirfieldBeacon withYaw(float value) { return new AirfieldBeacon(uuid, ownerUuid, ownerName, name, category, visibility, worldName, blockX, blockY, blockZ, value, active, createdAt); }
}
