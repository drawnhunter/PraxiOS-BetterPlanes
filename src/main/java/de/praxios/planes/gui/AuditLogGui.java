package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.model.PlaneAuditEntry;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class AuditLogGui extends PraxiOSGui {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private final PraxiOSBetterPlanesPlugin plugin;
    private final List<PlaneAuditEntry> entries = new ArrayList<>();
    private boolean loaded;

    public AuditLogGui(PraxiOSBetterPlanesPlugin plugin, UUID plane) {
        super(plugin, GuiType.AUDIT, plane, plugin.messages().component("gui.audit"), 54);
        this.plugin = plugin;
    }

    @Override
    public void render(Player player) {
        var managed = plugin.planeManager().byPlane(planeUuid());
        if (managed == null || !plugin.planeManager().inRange(player, managed, 6)) { player.closeInventory(); return; }
        if (!loaded) {
            plugin.repository().audit(planeUuid()).thenAccept(result -> plugin.scheduler().runGlobal(() -> {
                entries.clear(); entries.addAll(result); loaded = true; render(player);
            }));
            return;
        }
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        int slot = 0;
        for (PlaneAuditEntry entry : entries) {
            if (slot >= 45) break;
            inventory.setItem(slot++, item(Material.PAPER, net.kyori.adventure.text.Component.text(entry.actorName()), List.of(
                    net.kyori.adventure.text.Component.text(TIME.format(Instant.ofEpochMilli(entry.timestamp()))),
                    net.kyori.adventure.text.Component.text(entry.action()))));
        }
        inventory.setItem(49, item(Material.ARROW, plugin.messages().component("gui.back"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        if (event.getRawSlot() == 49) plugin.guiManager().open(player, new PlaneDashboardGui(plugin, planeUuid()));
        if (event.getRawSlot() == 53) player.closeInventory();
    }
}
