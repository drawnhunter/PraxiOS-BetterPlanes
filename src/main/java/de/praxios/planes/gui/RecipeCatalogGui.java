package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.crafting.PlaneRecipeRegistry;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class RecipeCatalogGui extends PraxiOSGui {
    private static final int[] MATRIX_SLOTS = {10,11,12,19,20,21,28,29,30};
    private final PraxiOSBetterPlanesPlugin plugin;
    private final List<PlaneRecipeRegistry.RecipeSpec> entries = new ArrayList<>();
    private final Deque<PlaneRecipeRegistry.RecipeSpec> history = new ArrayDeque<>();
    private PlaneRecipeRegistry.RecipeSpec detail;

    public RecipeCatalogGui(PraxiOSBetterPlanesPlugin plugin) {
        super(plugin, GuiType.RECIPES, null, plugin.messages().component("gui.recipes"), 54);
        this.plugin = plugin;
    }

    @Override
    public void render(Player player) {
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        if (detail == null) {
            entries.clear();
            for (PlaneRecipeRegistry.RecipeSpec spec : plugin.recipes().specs()) {
                if (entries.stream().noneMatch(existing -> sameProduct(existing.result(), spec.result()))) entries.add(spec);
            }
            int slot = 0;
            for (PlaneRecipeRegistry.RecipeSpec spec : entries) {
                if (slot >= 45) break;
                inventory.setItem(slot++, spec.result());
            }
        } else {
            ItemStack[] matrix = detail.displayMatrix();
            for (int i = 0; i < 9; i++) inventory.setItem(MATRIX_SLOTS[i], matrix[i]);
            inventory.setItem(24, detail.result());
            inventory.setItem(4, item(Material.KNOWLEDGE_BOOK, Component.text(detail.group().toUpperCase()), List.of()));
            List<PlaneRecipeRegistry.RecipeSpec> variants = variants(detail);
            for (int i = 0; i < variants.size(); i++) {
                inventory.setItem(45 + i, item(Material.PAPER, Component.text("Variant " + (char) ('A' + i)),
                        detail.key().equals(variants.get(i).key()) ? List.of(Component.text("Currently displayed")) : List.of()));
            }
        }
        inventory.setItem(49, item(Material.ARROW, plugin.messages().component("gui.back"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot == 53) { player.closeInventory(); return; }
        if (slot == 49) {
            if (!history.isEmpty()) detail = history.pop();
            else if (detail != null) detail = null;
            else { player.closeInventory(); return; }
            render(player);
            return;
        }
        if (detail == null) {
            if (slot >= 0 && slot < entries.size()) {
                detail = entries.get(slot);
                history.clear();
                render(player);
            }
            return;
        }
        List<PlaneRecipeRegistry.RecipeSpec> variants = variants(detail);
        if (slot >= 45 && slot < 45 + variants.size()) {
            detail = variants.get(slot - 45);
            render(player);
            return;
        }
        if (java.util.Arrays.stream(MATRIX_SLOTS).noneMatch(value -> value == slot)) return;
        ItemStack clicked = inventory.getItem(slot);
        PlaneRecipeRegistry.RecipeSpec linked = recipeProducing(clicked);
        if (linked != null && !linked.key().equals(detail.key())) {
            history.push(detail);
            detail = linked;
            render(player);
        }
    }

    private PlaneRecipeRegistry.RecipeSpec recipeProducing(ItemStack item) {
        if (!plugin.items().isCustom(item)) return null;
        for (PlaneRecipeRegistry.RecipeSpec spec : plugin.recipes().specs()) {
            if (sameProduct(spec.result(), item)) return spec;
        }
        return null;
    }

    private List<PlaneRecipeRegistry.RecipeSpec> variants(PlaneRecipeRegistry.RecipeSpec spec) {
        List<PlaneRecipeRegistry.RecipeSpec> result = new ArrayList<>();
        for (PlaneRecipeRegistry.RecipeSpec candidate : plugin.recipes().specs()) {
            if (sameProduct(candidate.result(), spec.result())) result.add(candidate);
        }
        return result;
    }

    private boolean sameProduct(ItemStack first, ItemStack second) {
        if (first == null || second == null) return false;
        var firstPart = plugin.items().partType(first);
        if (firstPart != null) return firstPart == plugin.items().partType(second);
        var firstModule = plugin.items().moduleType(first);
        if (firstModule != null) return firstModule == plugin.items().moduleType(second);
        var firstClass = plugin.items().planeClass(first);
        if (firstClass != null) return firstClass == plugin.items().planeClass(second)
                && plugin.items().itemType(first) == plugin.items().itemType(second);
        if (plugin.items().isWrench(first)) return plugin.items().isWrench(second);
        return first.isSimilar(second);
    }
}
