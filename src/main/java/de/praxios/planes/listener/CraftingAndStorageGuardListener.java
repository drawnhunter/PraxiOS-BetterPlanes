package de.praxios.planes.listener;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.crafting.PlaneRecipeRegistry;
import de.praxios.planes.physics.PlaneManager;
import de.praxios.planes.storage.PlanePdcKeys;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Keyed;
import org.bukkit.inventory.Recipe;

public final class CraftingAndStorageGuardListener implements Listener {
    private final PraxiOSBetterPlanesPlugin plugin;

    public CraftingAndStorageGuardListener(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        boolean customMatrix = false;
        for (ItemStack item : event.getInventory().getMatrix()) if (plugin.items().isCustom(item)) { customMatrix = true; break; }
        if (!(recipe instanceof Keyed keyed) || !keyed.getKey().getNamespace().equals(plugin.pdcKeys().planeUuid.getNamespace())) {
            if (customMatrix) event.getInventory().setResult(null);
            return;
        }
        ItemStack result = plugin.recipes().validateAndResult(keyed.getKey(), event.getInventory());
        if (result == null || !craftPermission(event.getView().getPlayer(), plugin.recipes().spec(keyed.getKey()))) event.getInventory().setResult(null);
        else event.getInventory().setResult(result);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(CraftItemEvent event) {
        Recipe recipe = event.getRecipe();
        if (!(recipe instanceof Keyed keyed) || !keyed.getKey().getNamespace().equals(plugin.pdcKeys().planeUuid.getNamespace())) {
            for (ItemStack item : event.getInventory().getMatrix()) if (plugin.items().isCustom(item)) { event.setCancelled(true); return; }
            return;
        }
        ItemStack result = plugin.recipes().validateAndResult(keyed.getKey(), event.getInventory());
        if (result == null || !craftPermission(event.getWhoClicked(), plugin.recipes().spec(keyed.getKey()))) { event.setCancelled(true); return; }
        event.setCurrentItem(result);
    }

    private boolean craftPermission(org.bukkit.entity.HumanEntity player, PlaneRecipeRegistry.RecipeSpec spec) {
        return spec != null && player.hasPermission("praxios.planes.craft." + spec.group());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEnchant(EnchantItemEvent event) {
        if (plugin.items().itemType(event.getItem()) == PlanePdcKeys.ItemType.PILOT_MENU_BOOK) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getInventory();
        PlaneManager.ManagedPlane cargo = cargo(top.getHolder());
        if (top.getType() == InventoryType.ENCHANTING && (plugin.items().itemType(event.getCursor()) == PlanePdcKeys.ItemType.PILOT_MENU_BOOK
                || plugin.items().itemType(event.getCurrentItem()) == PlanePdcKeys.ItemType.PILOT_MENU_BOOK)) event.setCancelled(true);
        if (cargo != null && cargoClick(event, cargo)) return;
        if (protectedBundleInteraction(event)) { event.setCancelled(true); return; }
        if (event.getClick() == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK) return;
        ItemStack moved = movedItem(event);
        if (!plugin.items().isProtectedStorageItem(moved)) return;
        boolean shiftIntoTop = event.isShiftClick() && event.getClickedInventory() != null && event.getClickedInventory() != top;
        boolean hotbarIntoTop = event.getAction() == InventoryAction.HOTBAR_SWAP && event.getClickedInventory() == top;
        if ((event.getClickedInventory() == top || shiftIntoTop || hotbarIntoTop) && forbidden(top)) event.setCancelled(true);
    }

    private boolean cargoClick(InventoryClickEvent event, PlaneManager.ManagedPlane managed) {
        boolean inCargo = event.getClickedInventory() == managed.cargo();
        boolean shiftInto = event.isShiftClick() && !inCargo;
        if (!inCargo && !shiftInto) return false;
        if (managed.plane().disassembling() || managed.plane().cargoLocked()) { event.setCancelled(true); return true; }
        if (event.getWhoClicked() instanceof Player player && !plugin.planeManager().hasPermission(player, managed, de.praxios.planes.core.trust.TrustPermission.CARGO_ACCESS)) {
            event.setCancelled(true); return true;
        }
        int slots = plugin.config().settings(managed.plane().planeClass()).cargoSlots();
        if (inCargo && event.getSlot() >= slots) event.setCancelled(true);
        if (shiftInto) {
            ItemStack item = event.getCurrentItem();
            if (item != null && forbiddenBundleOrShulker(item) && plugin.items().isProtectedStorageItem(event.getCursor())) event.setCancelled(true);
        }
        return false;
    }

    private boolean protectedBundleInteraction(InventoryClickEvent event) {
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        boolean protectedItem = plugin.items().isProtectedStorageItem(cursor) || plugin.items().isProtectedStorageItem(current);
        if (!protectedItem) return false;
        return isBundle(cursor) && current != null && !current.getType().isAir() || isBundle(current) && cursor != null && !cursor.getType().isAir();
    }

    private static ItemStack movedItem(InventoryClickEvent event) {
        if (event.getAction() == InventoryAction.HOTBAR_SWAP) return event.getWhoClicked().getInventory().getItem(event.getHotbarButton());
        if (event.isShiftClick()) return event.getCurrentItem();
        return event.getCursor();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (!plugin.items().isProtectedStorageItem(event.getOldCursor())) return;
        for (int slot : event.getRawSlots()) {
            if (slot < event.getInventory().getSize() && forbidden(event.getInventory())) { event.setCancelled(true); return; }
            ItemStack existing = event.getInventory().getItem(slot);
            if (isBundle(existing)) { event.setCancelled(true); return; }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHopper(InventoryMoveItemEvent event) {
        PlaneManager.ManagedPlane destinationCargo = cargo(event.getDestination().getHolder());
        if (destinationCargo != null) {
            if (destinationCargo.plane().disassembling() || destinationCargo.plane().cargoLocked()) event.setCancelled(true);
            else event.setCancelled(true);
            return;
        }
        if (plugin.items().isProtectedStorageItem(event.getItem()) && forbidden(event.getDestination())) event.setCancelled(true);
    }

    @EventHandler
    public void onCargoClose(InventoryCloseEvent event) {
        PlaneManager.ManagedPlane managed = cargo(event.getInventory().getHolder());
        if (managed != null) {
            plugin.planeManager().saveCargo(managed);
            plugin.dock().wake(managed);
        }
    }

    private PlaneManager.ManagedPlane cargo(InventoryHolder holder) {
        if (!(holder instanceof PlaneManager.CargoHolder cargo)) return null;
        return plugin.planeManager().byPlane(cargo.planeUuid());
    }

    private boolean forbidden(Inventory inventory) {
        InventoryType type = inventory.getType();
        if (type == InventoryType.SHULKER_BOX) return true;
        return type == InventoryType.ENDER_CHEST && plugin.config().blockEnderchestStorage();
    }

    private static boolean forbiddenBundleOrShulker(ItemStack item) {
        return item != null && (isBundle(item) || item.getType().name().endsWith("_SHULKER_BOX"));
    }

    private static boolean isBundle(ItemStack item) { return item != null && (item.getType() == Material.BUNDLE || item.getType().name().endsWith("_BUNDLE")); }
}
