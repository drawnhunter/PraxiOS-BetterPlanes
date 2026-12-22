package de.praxios.planes.core.safety;

import org.bukkit.Location;

public record ValidationResult(boolean valid, Location spawnLocation, String failMessageKey) {
    public static ValidationResult success(Location location) {
        return new ValidationResult(true, location.clone(), "");
    }

    public static ValidationResult failure(Location location, String key) {
        return new ValidationResult(false, location.clone(), key);
    }
}
