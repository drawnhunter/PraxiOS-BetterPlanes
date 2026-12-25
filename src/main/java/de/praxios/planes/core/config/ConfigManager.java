package de.praxios.planes.core.config;

import de.praxios.planes.model.PlaneClass;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ConfigManager {
    private final JavaPlugin plugin;
    private final Map<PlaneClass, ClassSettings> classes = new EnumMap<>(PlaneClass.class);
    private final Set<String> disabledWorlds = new HashSet<>();
    private final Map<Material, Double> surfaceMultipliers = new EnumMap<>(Material.class);
    private final Map<Material, Integer> fuels = new EnumMap<>(Material.class);
    private final Map<String, Integer> fleetGroups = new HashMap<>();

    public record ClassSettings(double maxSpeedBps, double minTakeoffSpeedBps, double maxAltitudeY,
                                double turnRateDegPerTick, double maxRollDeg, double maxHull,
                                double maxFuel, double fuelPerSec, int seats, int cargoSlots, int customModelData) {
    }

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        classes.clear();
        disabledWorlds.clear();
        surfaceMultipliers.clear();
        fuels.clear();
        fleetGroups.clear();
        ConfigurationSection groups = plugin.getConfig().getConfigurationSection("fleet-limit.groups");
        if ((groups == null || groups.getKeys(false).isEmpty()) && plugin.getConfig().getDefaults() != null) {
            groups = plugin.getConfig().getDefaults().getConfigurationSection("fleet-limit.groups");
        }
        if (groups != null) for (String name : groups.getKeys(false)) {
            int limit = Math.max(0, groups.getInt(name));
            fleetGroups.put(name.toLowerCase(Locale.ROOT), limit);
        }
        disabledWorlds.addAll(plugin.getConfig().getStringList("disabled-worlds"));
        for (PlaneClass type : PlaneClass.values()) {
            String path = "classes." + type.name() + ".";
            double maxSpeed = positive(path + "max-speed-bps", 1, 100);
            double takeoff = positive(path + "min-takeoff-speed-bps", 0.1, maxSpeed);
            double altitude = positive(path + "max-altitude-y", 50, 100000);
            double turn = positive(path + "turn-rate-deg-per-tick", 0.1, 20);
            double roll = positive(path + "max-roll-deg", 0, 60);
            double hull = positive(path + "max-hull", 1, 100000);
            double fuel = positive(path + "max-fuel", 1, 1000000);
            double use = positive(path + "fuel-per-sec", 0, 1000);
            int seats = boundedInt(path + "seats", 1, type == PlaneClass.CARGO_TWIN ? 4 : 2);
            int cargo = boundedInt(path + "cargo-slots", 1, type.defaultCargoSlots());
            int model = boundedInt(path + "custom-model-data", 0, 16777215);
            classes.put(type, new ClassSettings(maxSpeed, takeoff, altitude, turn, roll, hull, fuel, use, seats, cargo, model));
        }
        for (String name : plugin.getConfig().getStringList("surfaces.paved")) addSurface(name, 1.35);
        for (String name : plugin.getConfig().getStringList("surfaces.rough")) addSurface(name, 0.60);
        ConfigurationSection fuelSection = plugin.getConfig().getConfigurationSection("fuels");
        if (fuelSection != null) {
            for (String key : fuelSection.getKeys(false)) {
                Material material = Material.matchMaterial(key);
                int value = fuelSection.getInt(key);
                if (material != null && value > 0) fuels.put(material, value);
            }
        }
    }

    private void addSurface(String name, double value) {
        Material material = Material.matchMaterial(name);
        if (material != null) surfaceMultipliers.put(material, value);
        else if (name.endsWith("_CONCRETE")) {
            for (Material candidate : Material.values()) if (candidate.name().endsWith("_CONCRETE")) surfaceMultipliers.put(candidate, value);
        }
    }

    private double positive(String path, double min, double max) {
        double fallback = plugin.getConfig().getDefaults() == null ? min : plugin.getConfig().getDefaults().getDouble(path, min);
        return Math.clamp(plugin.getConfig().getDouble(path, fallback), min, max);
    }

    private int boundedInt(String path, int min, int max) {
        int fallback = plugin.getConfig().getDefaults() == null ? min : plugin.getConfig().getDefaults().getInt(path, min);
        return Math.clamp(plugin.getConfig().getInt(path, fallback), min, max);
    }

    public ClassSettings settings(PlaneClass type) { return classes.get(type); }
    public String language() { return plugin.getConfig().getString("language", "de").toLowerCase(Locale.ROOT); }
    public boolean worldEnabled(String world) { return !disabledWorlds.contains(world); }
    public boolean allowPassengerCombat() { return plugin.getConfig().getBoolean("allow-passenger-combat", false); }
    public boolean blockEnderchestStorage() { return plugin.getConfig().getBoolean("block-enderchest-storage", false); }
    public int disassemblySeconds() { return Math.clamp(plugin.getConfig().getInt("disassembly-seconds", 8), 1, 60); }
    public double throttleResponse() { return Math.clamp(plugin.getConfig().getDouble("physics.throttle-response-per-tick", 0.08), 0.001, 1); }
    public double speedResponse() { return Math.clamp(plugin.getConfig().getDouble("physics.speed-response-per-tick", 0.08), 0.001, 1); }
    public double brakeResponse() { return Math.clamp(plugin.getConfig().getDouble("physics.brake-response-per-tick", 0.15), 0.001, 1); }
    public int reverseDelay() { return Math.max(1, plugin.getConfig().getInt("physics.reverse-delay-ticks", 8)); }
    public double poweredReverse() { return Math.clamp(plugin.getConfig().getDouble("physics.powered-reverse-bps", -2.5), -20, 0); }
    public double manualReverse() { return Math.clamp(plugin.getConfig().getDouble("physics.manual-reverse-bps", -1.2), -20, 0); }
    public double maxStepHeight() { return Math.clamp(plugin.getConfig().getDouble("physics.max-step-height", 0.5), 0, 1); }
    public double renameCost() { return Math.max(0, plugin.getConfig().getDouble("economy.rename-cost", 0)); }
    public int fuelValue(Material material) { return fuels.getOrDefault(material, 0); }
    public Map<Material, Integer> fuels() { return Map.copyOf(fuels); }
    public double surfaceMultiplier(Material material) { return surfaceMultipliers.getOrDefault(material, plugin.getConfig().getDouble("surfaces.multipliers.default", 1.0)); }
    public double rainMultiplier() { return Math.clamp(plugin.getConfig().getDouble("surfaces.multipliers.rain", 0.85), 0.1, 1); }
    public double waterMultiplier() { return Math.clamp(plugin.getConfig().getDouble("surfaces.multipliers.water", 1.10), 0.1, 2); }
    public double softSpeedFactor() { return Math.clamp(plugin.getConfig().getDouble("chunk-brake.soft-speed-factor", 0.4), 0.05, 1); }
    public long chunkLoadCooldown() { return Math.max(1, plugin.getConfig().getLong("chunk-brake.load-cooldown-ticks", 20)); }
    public String modelKey(String id) { return plugin.getConfig().getString("item-models." + id + ".key", "praxios_planes:" + id.toLowerCase(Locale.ROOT)); }
    public float modelId(String id) {
        int fallback = switch (id) {
            case "PILOT_BOOK" -> 7410011;
            case "AIRFIELD_BEACON" -> 7410036;
            case "SATELLITE_DISH_OFF" -> 7410037;
            case "SATELLITE_DISH_ON" -> 7410038;
            default -> 1;
        };
        return Math.clamp(plugin.getConfig().getInt("item-models." + id + ".id", fallback), 1, 16777215);
    }
    public boolean fleetLimitEnabled() { return plugin.getConfig().getBoolean("fleet-limit.enabled", false); }
    public int defaultPlaneLimit() {
        int legacy = plugin.getConfig().getInt("default-plane-limit", 3);
        return Math.max(0, plugin.getConfig().getInt("fleet-limit.default", legacy));
    }
    public Map<String, Integer> fleetGroups() { return Map.copyOf(fleetGroups); }
    public double remoteInteractionRadius() { return Math.clamp(plugin.getConfig().getDouble("remote-interaction-radius", 12.0), 1, 64); }
    public boolean recipesEnabled() { return plugin.getConfig().getBoolean("recipes.enabled", true); }
    public boolean recipeGroup(String group) { return plugin.getConfig().getBoolean("recipes." + group, true); }
    public boolean audioEnabled() { return plugin.getConfig().getBoolean("audio.enabled", true); }
    public double audioVolumeMultiplier() { return Math.clamp(plugin.getConfig().getDouble("audio.master-volume-multiplier", 1.0), 0, 4); }
    public boolean assumePackInstalled() { return plugin.getConfig().getBoolean("audio.assume-pack-installed", false); }
    public boolean vanillaFallbackEnabled() { return plugin.getConfig().getBoolean("audio.vanilla-fallback-enabled", true); }
    public boolean beaconsEnabled() { return plugin.getConfig().getBoolean("beacons.enabled", true); }
    public boolean radioWaveEffects() { return plugin.getConfig().getBoolean("beacons.radio-wave-effects", true); }
    public int maxPublicBeaconsPerPlayer() { return Math.clamp(plugin.getConfig().getInt("beacons.max-public-per-player", 2), 0, 100); }
    public double autopilotHandoverRadius() { return Math.clamp(plugin.getConfig().getDouble("beacons.autopilot-handover-radius", 60.0), 1, 500); }
    public boolean hangarDockEnabled() { return plugin.getConfig().getBoolean("hangar-dock.enabled", true); }
    public int dockScanRadiusDefault() { return Math.clamp(plugin.getConfig().getInt("hangar-dock.scan-radius-default", 4), 1, 16); }
    public int dockScanRadiusCargoTwin() { return Math.clamp(plugin.getConfig().getInt("hangar-dock.scan-radius-cargo-twin", 5), 1, 16); }
    public int dockTickInterval() { return Math.clamp(plugin.getConfig().getInt("hangar-dock.tick-interval", 10), 1, 200); }
    public int dockItemsPerCycle() { return Math.clamp(plugin.getConfig().getInt("hangar-dock.items-per-cycle", 4), 1, 64); }
    public boolean resourcePackOnJoin() { return plugin.getConfig().getBoolean("resource-pack.send-on-join", false); }
    public String resourcePackUrl() { return plugin.getConfig().getString("resource-pack.url", ""); }
    public String resourcePackSha1() { return plugin.getConfig().getString("resource-pack.sha1", ""); }
    public boolean resourcePackRequired() { return plugin.getConfig().getBoolean("resource-pack.required", false); }
    public String resourcePackPrompt() { return plugin.getConfig().getString("resource-pack.prompt", "Optional Better Planes textures"); }
    public List<String> resourcePackSha1BytesHex() { return List.of(resourcePackSha1()); }
}
