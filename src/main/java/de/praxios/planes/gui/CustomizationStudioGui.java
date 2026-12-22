package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.core.trust.TrustPermission;
import de.praxios.planes.model.WoodStyle;
import de.praxios.planes.physics.PlaneManager;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;

public final class CustomizationStudioGui extends PraxiOSGui {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final WoodStyle[] woods = WoodStyle.values();
    private final DyeColor[] dyes = DyeColor.values();

    public CustomizationStudioGui(PraxiOSBetterPlanesPlugin plugin, java.util.UUID plane) {
        super(plugin, GuiType.CUSTOMIZATION, plane, plugin.messages().component("gui.customization"), 54);
        this.plugin = plugin;
    }

    @Override
    public void render(Player player) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null) { player.closeInventory(); return; }
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        for (int i = 0; i < woods.length; i++) inventory.setItem(i, item(woods[i].planks(), net.kyori.adventure.text.Component.text(woods[i].name()), List.of(net.kyori.adventure.text.Component.text("6 Planks + 1 Honeycomb"))));
        for (int i = 0; i < dyes.length; i++) inventory.setItem(18 + i, item(Material.valueOf(dyes[i].name() + "_DYE"), net.kyori.adventure.text.Component.text(dyes[i].name()), List.of(net.kyori.adventure.text.Component.text("4 Dye"))));
        inventory.setItem(49, item(Material.ARROW, plugin.messages().component("gui.back"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null) { player.closeInventory(); return; }
        if (!plugin.planeManager().hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return;
        int slot = event.getRawSlot();
        if (slot >= 0 && slot < woods.length) plugin.planeManager().changeWood(player, managed, woods[slot]);
        else if (slot >= 18 && slot < 18 + dyes.length) plugin.planeManager().changeDye(player, managed, dyes[slot - 18]);
        else if (slot == 49) { plugin.guiManager().open(player, new PlaneDashboardGui(plugin, planeUuid())); return; }
        else if (slot == 53) { player.closeInventory(); return; }
        render(player);
    }

    private PlaneManager.ManagedPlane managed(Player player) {
        var managed = plugin.planeManager().byPlane(planeUuid());
        return managed != null && plugin.planeManager().inRange(player, managed, 6) ? managed : null;
    }
}
