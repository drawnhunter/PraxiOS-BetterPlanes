package de.praxios.planes.hook;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

public final class CannabisCraftFuelHook {
    private static final NamespacedKey BIOFUEL = new NamespacedKey("praxios_bridge", "biofuel_units");
    private final boolean enabled;

    public CannabisCraftFuelHook(Plugin plugin) {
        enabled = plugin.getServer().getPluginManager().getPlugin("CannabisCraft") != null;
    }

    public int getBioFuelUnits(ItemStack stack) {
        if (!enabled || stack == null || !stack.hasItemMeta()) return 0;
        Integer units = stack.getItemMeta().getPersistentDataContainer().get(BIOFUEL, PersistentDataType.INTEGER);
        return units == null || units <= 0 ? 0 : units;
    }
}
