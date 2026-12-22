package de.praxios.planes.model;

import org.bukkit.Material;

public enum WoodStyle {
    OAK, SPRUCE, BIRCH, JUNGLE, ACACIA, DARK_OAK, MANGROVE, CHERRY, BAMBOO;

    public Material planks() {
        return Material.valueOf(name() + "_PLANKS");
    }

    public Material slab() {
        return Material.valueOf(name() + "_SLAB");
    }

    public Material boat() {
        return this == BAMBOO ? Material.BAMBOO_RAFT : Material.valueOf(name() + "_BOAT");
    }

    public static WoodStyle fromBoat(Material material) {
        for (WoodStyle style : values()) {
            if (style.boat() == material) return style;
        }
        return null;
    }

    public static WoodStyle fromPlanks(Material material) {
        for (WoodStyle style : values()) {
            if (style.planks() == material) return style;
        }
        return null;
    }
}
