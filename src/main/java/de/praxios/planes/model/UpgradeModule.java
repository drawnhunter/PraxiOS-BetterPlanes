package de.praxios.planes.model;

import org.bukkit.Material;

public enum UpgradeModule {
    EXTRA_FUEL_TANK("Extra Fuel Tank", Material.HONEY_BOTTLE),
    REINFORCED_PROPELLER("Reinforced Propeller", Material.AMETHYST_SHARD),
    AMPHIBIOUS_FLOATS("Amphibious Floats", Material.PRISMARINE_CRYSTALS),
    EMERGENCY_PARACHUTE("Emergency Parachute", Material.PHANTOM_MEMBRANE),
    AUTOPILOT_STABILIZER("Autopilot Stabilizer", Material.RECOVERY_COMPASS);

    private final String englishName;
    private final Material carrier;

    UpgradeModule(String englishName, Material carrier) {
        this.englishName = englishName;
        this.carrier = carrier;
    }

    public String englishName() {
        return englishName;
    }

    public Material carrier() {
        return carrier;
    }
}
