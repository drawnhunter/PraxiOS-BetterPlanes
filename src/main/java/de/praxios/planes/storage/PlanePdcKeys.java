package de.praxios.planes.storage;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

public final class PlanePdcKeys {
    public enum ItemType { CRAFT_PART, PLANE_KIT, PACKED_PLANE, UPGRADE_MODULE, REPAIR_WRENCH, PILOT_MENU_BOOK, AIRFIELD_BEACON }
    public enum EntityRole { ROOT, PART, SEAT, HITBOX, BEACON_DISH }

    public final NamespacedKey planeUuid;
    public final NamespacedKey beaconUuid;
    public final NamespacedKey entityRole;
    public final NamespacedKey parentPlaneUuid;
    public final NamespacedKey partId;
    public final NamespacedKey seatIndex;
    public final NamespacedKey planeClass;
    public final NamespacedKey ownerUuid;
    public final NamespacedKey ownerName;
    public final NamespacedKey customName;
    public final NamespacedKey nametagMode;
    public final NamespacedKey accessMode;
    public final NamespacedKey woodStyle;
    public final NamespacedKey wingDye;
    public final NamespacedKey hullHealth;
    public final NamespacedKey maxHullHealth;
    public final NamespacedKey fuelUnits;
    public final NamespacedKey maxFuelUnits;
    public final NamespacedKey autoRefuel;
    public final NamespacedKey ignitionUnlocked;
    public final NamespacedKey headlightOn;
    public final NamespacedKey installedModules;
    public final NamespacedKey cargoBytes;
    public final NamespacedKey itemType;
    public final NamespacedKey partType;
    public final NamespacedKey moduleId;

    public PlanePdcKeys(Plugin plugin) {
        planeUuid = key(plugin, "plane_uuid");
        beaconUuid = key(plugin, "beacon_uuid");
        entityRole = key(plugin, "entity_role");
        parentPlaneUuid = key(plugin, "parent_plane_uuid");
        partId = key(plugin, "part_id");
        seatIndex = key(plugin, "seat_index");
        planeClass = key(plugin, "plane_class");
        ownerUuid = key(plugin, "owner_uuid");
        ownerName = key(plugin, "owner_name");
        customName = key(plugin, "custom_name");
        nametagMode = key(plugin, "nametag_mode");
        accessMode = key(plugin, "access_mode");
        woodStyle = key(plugin, "wood_style");
        wingDye = key(plugin, "wing_dye");
        hullHealth = key(plugin, "hull_health");
        maxHullHealth = key(plugin, "max_hull_health");
        fuelUnits = key(plugin, "fuel_units");
        maxFuelUnits = key(plugin, "max_fuel_units");
        autoRefuel = key(plugin, "auto_refuel");
        ignitionUnlocked = key(plugin, "ignition_unlocked");
        headlightOn = key(plugin, "headlight_on");
        installedModules = key(plugin, "installed_modules");
        cargoBytes = key(plugin, "cargo_bytes");
        itemType = key(plugin, "item_type");
        partType = key(plugin, "part_type");
        moduleId = key(plugin, "module_id");
    }

    private static NamespacedKey key(Plugin plugin, String value) {
        return new NamespacedKey(plugin, value);
    }
}
