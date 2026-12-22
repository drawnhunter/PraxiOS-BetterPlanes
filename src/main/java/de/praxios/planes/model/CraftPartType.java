package de.praxios.planes.model;

import org.bukkit.Material;

public enum CraftPartType {
    PROPELLER("Propeller", Material.BREEZE_ROD),
    WING_SET("Wing Set", Material.LEATHER_HORSE_ARMOR),
    FUSELAGE("Fuselage", Material.SPRUCE_BOAT),
    LIGHT_ENGINE("Light Engine", Material.FURNACE_MINECART),
    HEAVY_TWIN_ENGINE("Heavy Twin Engine", Material.HOPPER_MINECART);

    private final String englishName;
    private final Material carrier;

    CraftPartType(String englishName, Material carrier) {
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
