package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.bridge.PraxiOSServiceBridge;
import de.praxios.planes.core.trust.TrustPermission;
import de.praxios.planes.core.ui.ChatRenameSession;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.core.ui.SoundPalette;
import de.praxios.planes.model.ControlProfile;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.physics.PlaneManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class PlaneDashboardGui extends PraxiOSGui {
    private final PraxiOSBetterPlanesPlugin planes;
    private final List<PraxiOSServiceBridge.ServiceTab> tabs;
    private final boolean readOnly;
    private final boolean remoteAccess;
    private final de.praxios.planes.storage.SqlitePlaneRepository.PlaneIndex snapshot;

    public PlaneDashboardGui(PraxiOSBetterPlanesPlugin plugin, java.util.UUID plane) {
        this(plugin, plane, false, null, false);
    }

    public PlaneDashboardGui(PraxiOSBetterPlanesPlugin plugin, java.util.UUID plane, boolean readOnly,
                             de.praxios.planes.storage.SqlitePlaneRepository.PlaneIndex snapshot) {
        this(plugin, plane, readOnly, snapshot, true);
    }

    private PlaneDashboardGui(PraxiOSBetterPlanesPlugin plugin, java.util.UUID plane, boolean readOnly,
                              de.praxios.planes.storage.SqlitePlaneRepository.PlaneIndex snapshot, boolean remoteAccess) {
        super(plugin, GuiType.DASHBOARD, plane, plugin.messages().component(readOnly ? "gui.dashboard-readonly" : "gui.dashboard", Map.of("name", planeName(plugin, plane, snapshot))), 54);
        this.planes = plugin;
        this.tabs = plugin.serviceBridge().tabs();
        this.readOnly = readOnly;
        this.snapshot = snapshot;
        this.remoteAccess = remoteAccess;
    }

    private static String planeName(PraxiOSBetterPlanesPlugin plugin, java.util.UUID id, de.praxios.planes.storage.SqlitePlaneRepository.PlaneIndex snapshot) {
        var managed = plugin.planeManager().byPlane(id);
        if (managed != null) return PlainTextComponentSerializer.plainText().serialize(plugin.displayName(managed.plane()));
        if (snapshot != null) return PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(snapshot.customName()));
        return id.toString();
    }

    @Override
    public void render(Player player) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null && readOnly) { renderSnapshot(player); return; }
        if (managed == null) { player.closeInventory(); return; }
        PlaneInstance plane = managed.plane();
        fill(Material.GRAY_STAINED_GLASS_PANE, planes.messages().component("gui.filler"));
        ItemStack black = item(Material.BLACK_STAINED_GLASS_PANE, planes.messages().component("gui.filler"), List.of());
        for (int i = 0; i < 9; i++) { inventory.setItem(i, black); inventory.setItem(45 + i, black); }
        if (readOnly) inventory.setItem(1, item(Material.RED_STAINED_GLASS_PANE, planes.messages().component("gui.read-only"), List.of(planes.messages().component("nearby-required", Map.of("radius", Integer.toString((int) planes.config().remoteInteractionRadius()))))));
        inventory.setItem(0, item(Material.ELYTRA, planes.displayName(plane), List.of(
                Component.text("Owner: " + plane.ownerName()), Component.text(plane.planeClass().englishName()),
                Component.text("Seats: " + PlaneSeatCount.count(plane)), Component.text("HP " + bar(plane.hullHealth(), plane.maxHullHealth()) + " " + plane.hullHealth() + "/" + plane.maxHullHealth()),
                Component.text("Fuel " + bar(plane.fuelUnits(), plane.maxFuelUnits()) + " " + plane.fuelUnits() + "/" + plane.maxFuelUnits()),
                Component.text(plane.root().getLocation().getWorld().getName() + " " + plane.root().getLocation().getBlockX() + "/" + plane.root().getLocation().getBlockY() + "/" + plane.root().getLocation().getBlockZ()))));
        for (int i = 0; i < tabs.size() && i < 5; i++) {
            var tab = tabs.get(i);
            inventory.setItem(2 + i, item(tab.icon(), MiniMessage.miniMessage().deserialize(tab.display()), tab.own() ? List.of(planes.messages().component("gui.read-only")) : List.of()));
        }
        inventory.setItem(8, item(Material.BOOK, planes.messages().component("gui.fleet-button"), List.of()));
        inventory.setItem(10, item(plane.engineRunning() ? Material.REDSTONE_TORCH : Material.LEVER, planes.messages().component("gui.engine"), List.of()));
        inventory.setItem(11, item(Material.NAME_TAG, planes.messages().component("gui.rename"), List.of(Component.text(plane.nametagMode().name()))));
        inventory.setItem(19, item(plane.headlightOn() ? Material.OCHRE_FROGLIGHT : Material.REDSTONE_LAMP, planes.messages().component("gui.lights"), List.of(Component.text(planes.planeManager().controlProfile(player).name()))));
        inventory.setItem(20, item(Material.PAINTING, planes.messages().component("gui.customize"), List.of()));
        List<UpgradeModule> modules = new ArrayList<>(plane.modules());
        int[] moduleSlots = {12,13,21};
        for (int i = 0; i < 3; i++) {
            if (i < modules.size()) inventory.setItem(moduleSlots[i], planes.items().createModule(modules.get(i)));
            else inventory.setItem(moduleSlots[i], item(Material.LIGHT_GRAY_STAINED_GLASS_PANE, Component.text("Empty module slot"), List.of()));
        }
        inventory.setItem(22, item(Material.KNOWLEDGE_BOOK, planes.messages().component("gui.recipes"), List.of()));
        inventory.setItem(14, item(Material.HOPPER_MINECART, planes.messages().component("gui.refuel"), List.of(Component.text(Math.round(plane.fuelUnits()) + " / " + Math.round(plane.maxFuelUnits())))));
        inventory.setItem(15, item(Material.COMPASS, planes.messages().component("gui.autopilot-button", Map.of("state", Boolean.toString(plane.autopilotHeading() || plane.autopilotAltitude()))), List.of()));
        inventory.setItem(23, item(Material.CHEST_MINECART, planes.messages().component("gui.cargo-button"), List.of()));
        inventory.setItem(29, item(Material.NOTE_BLOCK, planes.messages().component("gui.audio-button", Map.of("mode", planes.audio().audioMode(player).name())),
                List.of(planes.messages().component("gui.audio-lore"))));
        inventory.setItem(30, item(Material.COMPASS, planes.messages().component("beacon.nav-button"), List.of(planes.messages().component("beacon.nav-lore"))));
        inventory.setItem(32, item(Material.HOPPER, planes.messages().component("gui.auto-refuel", Map.of("state", Boolean.toString(plane.autoRefuel()))), List.of()));
        inventory.setItem(16, item(Material.TRIPWIRE_HOOK, planes.messages().component("gui.access", Map.of("mode", plane.accessMode().name())), List.of()));
        inventory.setItem(25, item(Material.PLAYER_HEAD, planes.messages().component("gui.trust-button"), List.of()));
        inventory.setItem(34, item(Material.PAPER, planes.messages().component("gui.transfer-button"), List.of()));
        inventory.setItem(45, item(Material.BARREL, planes.messages().component("gui.disassemble"), List.of()));
        inventory.setItem(49, item(Material.WRITABLE_BOOK, planes.messages().component("gui.audit-button"), List.of()));
        inventory.setItem(53, item(Material.BARRIER, planes.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        int slot = event.getRawSlot();
        boolean right = right(event.getClick());
        if (readOnly) {
            if (slot == 53) { player.closeInventory(); return; }
            if (slot == 8) { planes.guiManager().open(player, new FleetOverviewGui(planes, player.getUniqueId(), false)); return; }
            if (slot == 22) { planes.guiManager().open(player, new RecipeCatalogGui(planes)); return; }
            if (slot == 29) { planes.audio().cycle(player); render(player); return; }
            if (slot == 0) { planes.messages().send(player, "coordinates", Map.of("location", coordinates())); return; }
            planes.messages().actionbar(player, planes.messages().component("nearby-required", Map.of("radius", Integer.toString((int) planes.config().remoteInteractionRadius()))));
            SoundPalette.error(player);
            return;
        }
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed == null) { player.closeInventory(); return; }
        PlaneInstance plane = managed.plane();
        if (slot >= 2 && slot <= 6) {
            int index = slot - 2;
            if (index < tabs.size() && !tabs.get(index).own()) tabs.get(index).opener().accept(player);
            return;
        }
        switch (slot) {
            case 8 -> planes.guiManager().open(player, new FleetOverviewGui(planes, player.getUniqueId(), false));
            case 10 -> {
                if (right) {
                    if (!ownerAdmin(player, managed)) return;
                    plane.ignitionUnlocked(!plane.ignitionUnlocked());
                    planes.messages().send(player, plane.ignitionUnlocked() ? "ignition-unlocked" : "ignition-locked");
                } else {
                    boolean seated = planes.planeManager().pilot(managed) == player;
                    TrustPermission needed = seated ? TrustPermission.CO_PILOT : TrustPermission.REFUEL_REPAIR;
                    if (!planes.planeManager().hasPermission(player, managed, needed)) return;
                    if (plane.engineRunning()) { planes.planeManager().stopEngine(managed); planes.messages().send(player, "engine-off"); }
                    else planes.planeManager().startEngine(managed, seated ? player : null);
                }
            }
            case 11 -> {
                if (!ownerAdmin(player, managed)) return;
                if (right) { plane.nametagMode(plane.nametagMode().next()); planes.messages().send(player, "nametag-changed", Map.of("mode", plane.nametagMode().name())); }
                else { startRename(player, managed); return; }
            }
            case 19 -> {
                if (right) {
                    planes.planeManager().controlProfile(player, planes.planeManager().controlProfile(player) == ControlProfile.COMFORT ? ControlProfile.PILOT : ControlProfile.COMFORT);
                } else {
                    boolean seated = planes.planeManager().pilot(managed) == player;
                    if (!planes.planeManager().hasPermission(player, managed, seated ? TrustPermission.CO_PILOT : TrustPermission.REFUEL_REPAIR)) return;
                    plane.headlightOn(!plane.headlightOn());
                    planes.messages().send(player, plane.headlightOn() ? "headlight-on" : "headlight-off");
                }
            }
            case 20 -> {
                if (right) planes.planeManager().repair(player, managed);
                else { planes.guiManager().open(player, new CustomizationStudioGui(planes, plane.planeUuid())); return; }
            }
            case 12, 13, 21 -> {
                if (!planes.planeManager().hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return;
                UpgradeModule cursor = planes.items().moduleType(event.getCursor());
                if (cursor != null) {
                    ItemStack original = event.getCursor().clone();
                    ItemStack module = original.clone();
                    module.setAmount(1);
                    if (!player.getInventory().addItem(module).isEmpty()) return;
                    original.setAmount(original.getAmount() - 1);
                    player.getOpenInventory().setCursor(original.getAmount() == 0 ? null : original);
                    if (!planes.planeManager().installModule(player, managed, cursor)) {
                        planes.items().consumeMatching(player.getInventory(), item -> planes.items().moduleType(item) == cursor, 1);
                        original.setAmount(original.getAmount() + 1);
                        player.getOpenInventory().setCursor(original);
                        return;
                    }
                    return;
                }
                List<UpgradeModule> modules = new ArrayList<>(plane.modules());
                int index = List.of(12,13,21).indexOf(slot);
                if (index < modules.size()) planes.planeManager().removeModule(player, managed, modules.get(index));
            }
            case 22 -> { planes.guiManager().open(player, new RecipeCatalogGui(planes)); return; }
            case 14 -> {
                if (event.getCursor() != null && !event.getCursor().getType().isAir()) planes.planeManager().refuelCursor(player, managed);
                else planes.planeManager().refuelOnce(player, managed, player.getInventory());
            }
            case 15 -> {
                if (!plane.hasModule(UpgradeModule.AUTOPILOT_STABILIZER)) { planes.messages().send(player, "module-missing"); return; }
                planes.planeManager().physics().toggleAutopilot(managed);
            }
            case 23 -> { planes.planeManager().openCargo(player, managed); return; }
            case 29 -> planes.audio().cycle(player);
            case 30 -> { planes.guiManager().open(player, new de.praxios.planes.gui.BeaconNavigationGui(planes)); return; }
            case 32 -> {
                if (!planes.planeManager().hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return;
                plane.autoRefuel(!plane.autoRefuel());
                planes.messages().send(player, plane.autoRefuel() ? "auto-refuel-on" : "auto-refuel-off");
            }
            case 16 -> {
                if (!ownerAdmin(player, managed)) return;
                plane.accessMode(plane.accessMode().next());
                planes.messages().send(player, "access-changed", Map.of("mode", plane.accessMode().name()));
            }
            case 25 -> { if (ownerAdmin(player, managed)) { planes.guiManager().open(player, new TrustMatrixGui(planes, plane.planeUuid())); return; } }
            case 34 -> { if (ownerAdmin(player, managed)) { planes.guiManager().open(player, new OwnershipTransferGui(planes, plane.planeUuid())); return; } }
            case 45 -> {
                if (!ownerAdmin(player, managed)) return;
                if (!hasWrench(player)) { planes.messages().send(player, "wrench-required"); return; }
                planes.planeManager().startDisassembly(player, managed, planes.planeManager().isAdmin(player) && !planes.planeManager().isOwner(player, managed));
                player.closeInventory(); return;
            }
            case 49 -> { planes.guiManager().open(player, new AuditLogGui(planes, plane.planeUuid())); return; }
            case 53 -> { player.closeInventory(); return; }
            default -> { return; }
        }
        planes.planeManager().updateVisual(managed);
        planes.repository().savePlane(plane, false);
        SoundPalette.click(player);
        render(player);
    }

    @Override
    public void onClose(Player player) {
        PlaneManager.ManagedPlane managed = managed(player);
        if (managed != null) planes.dock().wake(managed);
    }

    private void renderSnapshot(Player player) {
        fill(Material.GRAY_STAINED_GLASS_PANE, planes.messages().component("gui.filler"));
        inventory.setItem(1, item(Material.RED_STAINED_GLASS_PANE, planes.messages().component("gui.read-only"), List.of(planes.messages().component("nearby-required", Map.of("radius", Integer.toString((int) planes.config().remoteInteractionRadius()))))));
        if (snapshot != null) {
            inventory.setItem(0, item(Material.ELYTRA, MiniMessage.miniMessage().deserialize(snapshot.customName()), List.of(
                    Component.text("Owner: " + snapshot.ownerName()), Component.text(snapshot.planeClass()),
                    Component.text("HP " + bar(snapshot.hull(), snapshot.maxHull()) + " | Fuel " + bar(snapshot.fuel(), snapshot.maxFuel())),
                    Component.text("Modules: " + (snapshot.modules().isBlank() ? "None" : snapshot.modules())),
                    Component.text(coordinates()))));
        }
        inventory.setItem(8, item(Material.BOOK, planes.messages().component("gui.fleet-button"), List.of()));
        inventory.setItem(22, item(Material.KNOWLEDGE_BOOK, planes.messages().component("gui.recipes"), List.of()));
        inventory.setItem(29, item(Material.NOTE_BLOCK, planes.messages().component("gui.audio-button", Map.of("mode", planes.audio().audioMode(player).name())),
                List.of(planes.messages().component("gui.audio-lore"))));
        inventory.setItem(53, item(Material.BARRIER, planes.messages().component("gui.close"), List.of()));
    }

    private String coordinates() {
        if (snapshot != null) return snapshot.worldName() + " " + Math.round(snapshot.x()) + "/" + Math.round(snapshot.y()) + "/" + Math.round(snapshot.z());
        var managed = planes.planeManager().byPlane(planeUuid());
        if (managed != null) {
            var location = managed.rig().root().getLocation();
            return location.getWorld().getName() + " " + location.getBlockX() + "/" + location.getBlockY() + "/" + location.getBlockZ();
        }
        return "Unknown";
    }

    private boolean hasWrench(Player player) {
        for (ItemStack item : player.getInventory().getContents()) if (planes.items().isWrench(item)) return true;
        return false;
    }

    private boolean ownerAdmin(Player player, PlaneManager.ManagedPlane managed) {
        if (!planes.planeManager().isOwner(player, managed) && !planes.planeManager().isAdmin(player)) { planes.messages().send(player, "not-owner"); return false; }
        return true;
    }

    private PlaneManager.ManagedPlane managed(Player player) {
        PlaneManager.ManagedPlane managed = planes.planeManager().byPlane(planeUuid());
        if (managed == null) return null;
        if (readOnly) return managed;
        double radius = remoteAccess ? planes.config().remoteInteractionRadius() : 6;
        return planes.planeManager().inRange(player, managed, radius) ? managed : null;
    }

    private void startRename(Player player, PlaneManager.ManagedPlane managed) {
        if (!player.hasPermission("praxios.planes.rename")) { planes.messages().send(player, "no-permission"); return; }
        double cost = planes.config().renameCost();
        if (cost > 0 && (planes.hooks().vault() == null || !planes.hooks().vault().canAfford(player, cost))) { planes.messages().send(player, "rename-cost"); return; }
        new ChatRenameSession(planes, player, managed.plane().planeUuid(), (online, input) -> {
            PlaneManager.ManagedPlane current = planes.planeManager().byPlane(managed.plane().planeUuid());
            double allowedRange = remoteAccess ? planes.config().remoteInteractionRadius() : 6;
            if (current == null || !planes.planeManager().inRange(online, current, allowedRange) || !ownerAdmin(online, current)) return;
            boolean color = online.hasPermission("praxios.planes.rename.color");
            String stored = color ? MiniMessage.miniMessage().serialize(MiniMessage.miniMessage().deserialize(input)) : MiniMessage.miniMessage().escapeTags(input);
            int visible = PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(stored)).codePointCount(0, PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(stored)).length());
            if (visible > 32) { planes.messages().send(online, "rename-too-long"); return; }
            if (cost > 0 && !planes.hooks().vault().charge(online, cost)) { planes.messages().send(online, "rename-cost"); return; }
            current.plane().customName(stored);
            planes.planeManager().updateVisual(current);
            planes.repository().savePlane(current.plane(), false);
            planes.planeManager().audit(current, online.getName(), "RENAMED");
            planes.messages().send(online, "rename-complete", Map.of("name", PlainTextComponentSerializer.plainText().serialize(planes.displayName(current.plane()))));
        });
    }

    private static String bar(double value, double max) {
        int filled = max <= 0 ? 0 : (int) Math.round(Math.clamp(value / max, 0, 1) * 10);
        return "|".repeat(filled) + ".".repeat(10 - filled);
    }

    private static final class PlaneSeatCount {
        private static int count(PlaneInstance plane) { return de.praxios.planes.render.PlaneBlueprints.get(plane.planeClass()).seats().size(); }
    }
}
