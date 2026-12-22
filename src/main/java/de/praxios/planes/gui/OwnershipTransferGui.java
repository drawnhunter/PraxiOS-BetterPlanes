package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.ui.ChatRenameSession;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.physics.PlaneManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class OwnershipTransferGui extends PraxiOSGui {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<Integer, UUID> targets = new HashMap<>();

    public OwnershipTransferGui(PraxiOSBetterPlanesPlugin plugin, UUID plane) {
        super(plugin, GuiType.TRANSFER, plane, plugin.messages().component("gui.transfer"), 54);
        this.plugin = plugin;
    }

    @Override
    public void render(Player player) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null) { player.closeInventory(); return; }
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        targets.clear();
        int slot = 0;
        for (Player target : player.getWorld().getPlayers()) {
            if (slot >= 45) break;
            if (target.equals(player) || target.getLocation().distanceSquared(player.getLocation()) > 15 * 15) continue;
            ItemStack head = item(Material.PLAYER_HEAD, Component.text(target.getName()), List.of(Component.text("Left: free transfer | Right: set Vault price")));
            head.editMeta(meta -> { if (meta instanceof SkullMeta skull) skull.setOwningPlayer(target); });
            inventory.setItem(slot, head); targets.put(slot++, target.getUniqueId());
        }
        inventory.setItem(49, item(Material.ARROW, plugin.messages().component("gui.back"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null || !ownerAdmin(player, managed)) { player.closeInventory(); return; }
        int slot = event.getRawSlot();
        UUID targetId = targets.get(slot);
        if (targetId != null) {
            Player target = plugin.getServer().getPlayer(targetId);
            if (target == null || target.getWorld() != player.getWorld() || target.getLocation().distanceSquared(player.getLocation()) > 15 * 15) return;
            if (!right(event.getClick())) { plugin.transfers().offer(player, target, managed, 0); player.closeInventory(); }
            else new ChatRenameSession(plugin, player, planeUuid(), Component.text("Enter a non-negative Vault price, or 0 for a free transfer. [Cancel]").clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/bp rename cancel")), (online, input) -> {
                PlaneManager.ManagedPlane current = plugin.planeManager().byPlane(planeUuid());
                Player currentTarget = plugin.getServer().getPlayer(targetId);
                if (current == null || currentTarget == null) return;
                try {
                    double price = Double.parseDouble(input);
                    if (!Double.isFinite(price) || price < 0) throw new NumberFormatException();
                    plugin.transfers().offer(online, currentTarget, current, price);
                } catch (NumberFormatException exception) { plugin.messages().send(online, "invalid-number"); }
            });
            return;
        }
        if (slot == 49) plugin.guiManager().open(player, new PlaneDashboardGui(plugin, planeUuid()));
        if (slot == 53) player.closeInventory();
    }

    private PlaneManager.ManagedPlane managed(Player player) {
        var managed = plugin.planeManager().byPlane(planeUuid());
        return managed != null && plugin.planeManager().inRange(player, managed, 6) ? managed : null;
    }

    private boolean ownerAdmin(Player player, PlaneManager.ManagedPlane managed) {
        return plugin.planeManager().isOwner(player, managed) || plugin.planeManager().isAdmin(player);
    }
}
