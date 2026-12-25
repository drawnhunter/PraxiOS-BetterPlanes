package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.model.AirfieldBeacon;
import de.praxios.planes.physics.BeaconNavigationManager;
import de.praxios.planes.physics.PlaneManager;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class BeaconNavigationGui extends PraxiOSGui {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<Integer, UUID> slots = new HashMap<>();

    public BeaconNavigationGui(PraxiOSBetterPlanesPlugin plugin) {
        super(plugin, GuiType.BEACON_NAVIGATION, null, plugin.messages().component("beacon.nav-title"), 54);
        this.plugin = plugin;
    }

    @Override
    public void render(Player player) {
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        slots.clear();
        List<AirfieldBeacon> visible = new ArrayList<>(plugin.beacons().all().stream()
                .filter(beacon -> beacon.location().getWorld() == player.getWorld() && plugin.beacons().visibleTo(player, beacon)).toList());
        visible.sort(Comparator.comparingDouble(beacon -> BeaconNavigationManager.horizontalDistance(player.getLocation(), beacon.location())));
        int slot = 0;
        for (AirfieldBeacon beacon : visible) {
            if (slot >= 45) break;
            double distance = BeaconNavigationManager.horizontalDistance(player.getLocation(), beacon.location());
            double bearing = BeaconNavigationManager.bearing(player.getLocation(), beacon.location());
            slots.put(slot, beacon.uuid());
            inventory.setItem(slot++, item(beacon.active() ? Material.ENDER_PEARL : Material.GRAY_DYE,
                    net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(beacon.name()),
                    List.of(plugin.messages().component(beacon.active() ? "beacon.online" : "beacon.offline"),
                            plugin.messages().component("beacon.distance", Map.of("distance", Long.toString(Math.round(distance)))),
                            plugin.messages().component("beacon.direction", Map.of("direction", BeaconNavigationManager.compass(bearing))))));
        }
        inventory.setItem(49, item(Material.COMPASS, plugin.messages().component("beacon.nav-off"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot == 53) { player.closeInventory(); return; }
        if (slot == 49) {
            PlaneManager.ManagedPlane managed = plugin.planeManager().targeted(player, 6);
            if (managed != null) plugin.navigation().off(managed);
            player.closeInventory();
            return;
        }
        UUID id = slots.get(slot);
        if (id == null) return;
        AirfieldBeacon beacon = plugin.beacons().byUuid(id);
        if (beacon == null || !beacon.active()) {
            plugin.messages().send(player, "beacon-offline-target");
            render(player);
            return;
        }
        PlaneManager.ManagedPlane managed = plugin.planeManager().targeted(player, 6);
        if (managed == null) { plugin.messages().send(player, "not-looking"); return; }
        if (plugin.navigation().setTarget(managed, player, beacon)) player.closeInventory();
    }
}
