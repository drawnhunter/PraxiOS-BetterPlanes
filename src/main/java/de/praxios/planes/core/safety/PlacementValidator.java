package de.praxios.planes.core.safety;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.UpgradeModule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

import java.util.Set;

public final class PlacementValidator {
    private static final Set<Material> HAZARDS = Set.of(Material.LAVA, Material.FIRE, Material.SOUL_FIRE, Material.MAGMA_BLOCK, Material.CACTUS, Material.POWDER_SNOW);
    private final PraxiOSBetterPlanesPlugin plugin;

    public PlacementValidator(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    public ValidationResult validate(Player player, Location requested, ItemStack stack) {
        PlaneClass type = plugin.items().planeClass(stack);
        if (type == null || requested.getWorld() == null) return ValidationResult.failure(requested, "not-found");
        Location location = requested.clone();
        if (!plugin.config().worldEnabled(location.getWorld().getName())) return ValidationResult.failure(location, "world-disabled");
        boolean waterCapable = type == PlaneClass.FLOATPLANE;
        if (plugin.items().itemType(stack) == de.praxios.planes.storage.PlanePdcKeys.ItemType.PACKED_PLANE) {
            try {
                String modules = stack.getItemMeta().getPersistentDataContainer().get(plugin.pdcKeys().installedModules, org.bukkit.persistence.PersistentDataType.STRING);
                waterCapable = waterCapable || de.praxios.planes.storage.PlanePdcSerializer.parseModules(modules).contains(UpgradeModule.AMPHIBIOUS_FLOATS);
            } catch (de.praxios.planes.storage.PlanePdcSerializer.DataException | RuntimeException exception) {
                return ValidationResult.failure(location, "not-found");
            }
        }
        int width = type == PlaneClass.CARGO_TWIN ? 6 : 4;
        int height = 3;
        if (!insideBorder(location, width)) return ValidationResult.failure(location, "placement-border");
        var claim = plugin.hooks().claims().canPlace(player, location);
        if (!claim.allowed()) return ValidationResult.failure(location, claim.failMessageKey());

        Block base = location.clone().subtract(0,1,0).getBlock();
        boolean waterSurface = isWaterSurface(location.getBlock()) || isWaterSurface(base);
        if (waterSurface && waterCapable) {
            if (isWaterSurface(base)) location = base.getLocation().add(0.5,1,0.5);
        } else if (!base.isSolid()) return ValidationResult.failure(location, "placement-ground");
        if (HAZARDS.contains(base.getType()) || HAZARDS.contains(location.getBlock().getType())) return ValidationResult.failure(location, "placement-ground");

        int low = -width / 2;
        int high = low + width - 1;
        for (int x = low; x <= high; x++) for (int y = 0; y < height; y++) for (int z = low; z <= high; z++) {
            int blockX = location.getBlockX() + x;
            int blockZ = location.getBlockZ() + z;
            if (!location.getWorld().isChunkLoaded(blockX >> 4, blockZ >> 4)) return ValidationResult.failure(location, "placement-volume");
            Block block = location.getWorld().getBlockAt(blockX, location.getBlockY() + y, blockZ);
            if (HAZARDS.contains(block.getType())) return ValidationResult.failure(location, "placement-ground");
            if (block.getType() == Material.WATER && waterCapable && y == 0 && isWaterSurface(block)) continue;
            if (!block.isPassable() || !block.getType().isAir() && block.isLiquid()) return ValidationResult.failure(location, "placement-volume");
        }
        BoundingBox box = BoundingBox.of(location.clone().add(low,0,low), location.clone().add(high + 1,height,high + 1));
        for (Entity entity : location.getWorld().getNearbyEntities(box)) {
            if (plugin.planeManager().byEntity(entity.getUniqueId()) != null) return ValidationResult.failure(location, "placement-entity");
            if (entity.getUniqueId().equals(player.getUniqueId())) continue;
            if (!entity.getPassengers().isEmpty() || entity instanceof Player) return ValidationResult.failure(location, "placement-entity");
        }
        location.setYaw(player.getLocation().getYaw());
        location.setPitch(0);
        return ValidationResult.success(location);
    }

    private static boolean insideBorder(Location location, int width) {
        WorldBorder border = location.getWorld().getWorldBorder();
        double half = width / 2.0 + 5.0;
        double dx = Math.abs(location.getX() - border.getCenter().getX());
        double dz = Math.abs(location.getZ() - border.getCenter().getZ());
        return dx + half <= border.getSize() / 2 && dz + half <= border.getSize() / 2;
    }

    private static boolean isWaterSurface(Block block) {
        return block.getType() == Material.WATER && block.getRelative(0,1,0).isPassable();
    }

}
