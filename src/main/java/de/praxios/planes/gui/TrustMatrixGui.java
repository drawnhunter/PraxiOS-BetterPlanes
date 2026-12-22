package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.trust.TrustEntry;
import de.praxios.planes.core.trust.TrustPermission;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.physics.PlaneManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TrustMatrixGui extends PraxiOSGui {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<Integer, UUID> nearby = new HashMap<>();
    private final Map<Integer, EntryAction> actions = new HashMap<>();
    private record EntryAction(UUID player, TrustPermission permission, boolean remove) { }

    public TrustMatrixGui(PraxiOSBetterPlanesPlugin plugin, UUID plane) {
        super(plugin, GuiType.TRUST, plane, plugin.messages().component("gui.trust"), 54);
        this.plugin = plugin;
    }

    @Override
    public void render(Player player) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null) { player.closeInventory(); return; }
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        nearby.clear(); actions.clear();
        int slot = 0;
        for (Player target : player.getWorld().getPlayers()) {
            if (slot >= 8) break;
            if (target.equals(player) || managed.trust().containsKey(target.getUniqueId())) continue;
            LocationRange range = new LocationRange(player, target);
            if (!range.valid) continue;
            nearby.put(slot, target.getUniqueId());
            inventory.setItem(slot++, head(target.getUniqueId(), target.getName(), "Click to add"));
        }
        int row = 1;
        for (TrustEntry entry : managed.trust().values()) {
            if (row >= 5) break;
            int start = row * 9;
            inventory.setItem(start, head(entry.trustedUuid(), entry.trustedName(), "Stored trust entry"));
            TrustPermission[] permissions = TrustPermission.values();
            for (int i = 0; i < permissions.length; i++) {
                boolean enabled = entry.has(permissions[i]);
                inventory.setItem(start + 2 + i, item(enabled ? Material.LIME_DYE : Material.GRAY_DYE, net.kyori.adventure.text.Component.text(permissions[i].name()), List.of()));
                actions.put(start + 2 + i, new EntryAction(entry.trustedUuid(), permissions[i], false));
            }
            inventory.setItem(start + 8, item(Material.BARRIER, net.kyori.adventure.text.Component.text("Remove " + entry.trustedName()), List.of()));
            actions.put(start + 8, new EntryAction(entry.trustedUuid(), null, true));
            row++;
        }
        inventory.setItem(49, item(Material.ARROW, plugin.messages().component("gui.back"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null || !ownerAdmin(player, managed)) { player.closeInventory(); return; }
        int slot = event.getRawSlot();
        if (nearby.containsKey(slot)) {
            UUID id = nearby.get(slot);
            Player target = Bukkit.getPlayer(id);
            if (target == null || !new LocationRange(player, target).valid) return;
            plugin.planeManager().saveTrust(managed, new TrustEntry(id, target.getName(), EnumSet.noneOf(TrustPermission.class)));
            plugin.planeManager().audit(managed, player.getName(), "TRUST_ADD_" + target.getName());
            render(player); return;
        }
        EntryAction action = actions.get(slot);
        if (action != null) {
            TrustEntry old = managed.trust().get(action.player());
            if (old == null) return;
            if (action.remove()) plugin.planeManager().removeTrust(managed, action.player());
            else {
                TrustEntry changed = new TrustEntry(old.trustedUuid(), old.trustedName(), old.permissions());
                changed.toggle(action.permission());
                plugin.planeManager().saveTrust(managed, changed);
            }
            plugin.planeManager().audit(managed, player.getName(), "TRUST_UPDATE_" + old.trustedName());
            render(player); return;
        }
        if (slot == 49) plugin.guiManager().open(player, new PlaneDashboardGui(plugin, planeUuid()));
        if (slot == 53) player.closeInventory();
    }

    private ItemStack head(UUID id, String name, String description) {
        ItemStack item = item(Material.PLAYER_HEAD, net.kyori.adventure.text.Component.text(name), List.of(net.kyori.adventure.text.Component.text(description)));
        item.editMeta(meta -> { if (meta instanceof SkullMeta skull) skull.setOwningPlayer(Bukkit.getOfflinePlayer(id)); });
        return item;
    }

    private PlaneManager.ManagedPlane managed(Player player) {
        var managed = plugin.planeManager().byPlane(planeUuid());
        return managed != null && plugin.planeManager().inRange(player, managed, 6) ? managed : null;
    }

    private boolean ownerAdmin(Player player, PlaneManager.ManagedPlane managed) {
        return plugin.planeManager().isOwner(player, managed) || plugin.planeManager().isAdmin(player);
    }

    private static final class LocationRange {
        private final boolean valid;
        private LocationRange(Player first, Player second) {
            valid = first.getWorld() == second.getWorld() && first.getLocation().distanceSquared(second.getLocation()) <= 15 * 15;
        }
    }
}
