package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.physics.PlaneManager;
import de.praxios.planes.storage.SqlitePlaneRepository;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class FleetOverviewGui extends PraxiOSGui {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final UUID owner;
    private final boolean adminInspect;
    private final List<SqlitePlaneRepository.PlaneIndex> entries = new ArrayList<>();
    private final Map<Integer, UUID> slots = new HashMap<>();
    private UUID confirmation;
    private boolean loaded;
    private boolean sharedView;

    public FleetOverviewGui(PraxiOSBetterPlanesPlugin plugin, UUID owner, boolean adminInspect) {
        super(plugin, GuiType.FLEET, null, plugin.messages().component("gui.fleet"), 54);
        this.plugin = plugin;
        this.owner = owner;
        this.adminInspect = adminInspect;
    }

    @Override
    public void render(Player player) {
        if (!loaded) {
            inventory.clear();
            inventory.setItem(4, item(Material.CLOCK, Component.text("Loading..."), List.of()));
            var query = sharedView ? plugin.repository().planesSharedWith(player.getUniqueId()) : plugin.repository().planesOf(owner);
            query.thenAccept(result -> plugin.scheduler().runGlobal(() -> {
                entries.clear(); entries.addAll(result); loaded = true; render(player);
            }));
            return;
        }
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        slots.clear();
        int slot = 0;
        for (SqlitePlaneRepository.PlaneIndex index : entries) {
            while (slot < 45 && slot % 9 == 8) slot++;
            if (slot >= 45) break;
            UUID id = UUID.fromString(index.planeUuid());
            slots.put(slot, id);
            inventory.setItem(slot++, item(index.packed() ? Material.CHEST_MINECART : Material.ELYTRA,
                    MiniMessage.miniMessage().deserialize(index.customName()), List.of(
                    Component.text(index.planeClass()), Component.text(status(player, index)),
                    Component.text("HP " + bar(index.hull(), index.maxHull()) + " | Fuel " + bar(index.fuel(), index.maxFuel())),
                    Component.text("Modules: " + (index.modules().isBlank() ? "None" : index.modules())),
                    Component.text("Owner: " + index.ownerName()),
                    Component.text(adminInspect ? "Left: dashboard | Right twice: safe pack" : "Left: dashboard (12-block interaction radius)"))));
        }
        if (!adminInspect) inventory.setItem(48, item(Material.HOPPER, plugin.messages().component("fleet.filter", Map.of("mode", sharedView ? "SHARED" : "OWN")), List.of()));
        inventory.setItem(49, item(Material.ARROW, plugin.messages().component("gui.back"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    private String status(Player player, SqlitePlaneRepository.PlaneIndex index) {
        if (index.packed()) return "📦 Packed";
        PlaneManager.ManagedPlane managed = plugin.planeManager().byPlane(UUID.fromString(index.planeUuid()));
        if (managed != null && managed.rig().root().isValid()) {
            var root = managed.rig().root().getLocation();
            if (root.getWorld() == player.getWorld()) {
                return "🟢 " + Math.round(Math.sqrt(root.distanceSquared(player.getLocation()))) + " blocks away";
            }
        }
        return "🔒 " + index.worldName() + " " + Math.round(index.x()) + "/" + Math.round(index.y()) + "/" + Math.round(index.z());
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot == 53) { player.closeInventory(); return; }
        if (slot == 49) { plugin.guiManager().open(player, new AviationHubGui(plugin)); return; }
        if (slot == 48 && !adminInspect) { sharedView = !sharedView; loaded = false; render(player); return; }
        UUID plane = slots.get(slot);
        if (plane == null) return;
        SqlitePlaneRepository.PlaneIndex index = entries.stream().filter(entry -> entry.planeUuid().equals(plane.toString())).findFirst().orElse(null);
        PlaneManager.ManagedPlane managed = plugin.planeManager().byPlane(plane);
        if (event.isRightClick() && adminInspect) {
            if (!plane.equals(confirmation)) { confirmation = plane; return; }
            if (managed != null && plugin.planeManager().inRange(player, managed, 6)) {
                plugin.planeManager().startDisassembly(player, managed, true);
                player.closeInventory();
            } else plugin.messages().send(player, "not-loaded");
            confirmation = null;
            return;
        }
        boolean readOnly = managed == null || !plugin.planeManager().inRange(player, managed, plugin.config().remoteInteractionRadius());
        plugin.guiManager().open(player, new PlaneDashboardGui(plugin, plane, readOnly, index));
    }

    private static String bar(double value, double max) {
        int filled = max <= 0 ? 0 : (int) Math.round(Math.clamp(value / max, 0, 1) * 10);
        return "|".repeat(filled) + ".".repeat(10 - filled);
    }
}
