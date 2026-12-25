package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.ui.ChatRenameSession;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.model.AirfieldBeacon;
import de.praxios.planes.model.BeaconVisibility;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class BeaconConfigGui extends PraxiOSGui {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final UUID beaconUuid;

    public BeaconConfigGui(PraxiOSBetterPlanesPlugin plugin, UUID beaconUuid) {
        super(plugin, GuiType.BEACON_CONFIG, beaconUuid, plugin.messages().component("beacon.config-title"), 27);
        this.plugin = plugin;
        this.beaconUuid = beaconUuid;
    }

    @Override
    public void render(Player player) {
        AirfieldBeacon beacon = plugin.beacons().byUuid(beaconUuid);
        if (beacon == null || !plugin.beacons().canConfigure(player, beacon)) { player.closeInventory(); return; }
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        inventory.setItem(4, item(beacon.active() ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                plugin.messages().component(beacon.active() ? "beacon.online" : "beacon.offline"),
                List.of(plugin.messages().component("beacon.redstone-help"))));
        inventory.setItem(10, item(Material.NAME_TAG, plugin.messages().component("beacon.rename"), List.of(plugin.messages().component("beacon.rename-lore"))));
        inventory.setItem(12, item(categoryIcon(beacon), localized("beacon.category-name." + beacon.category().name()), List.of(plugin.messages().component("beacon.category-lore"))));
        inventory.setItem(14, item(beacon.visibility() == BeaconVisibility.PUBLIC ? Material.ENDER_EYE : Material.ENDER_PEARL,
                localized("beacon.visibility-name." + beacon.visibility().name()),
                List.of(plugin.messages().component("beacon.visibility-lore"), plugin.messages().component("beacon.public-limit", Map.of("limit", Integer.toString(plugin.config().maxPublicBeaconsPerPlayer()))))));
        inventory.setItem(16, item(Material.COMPASS, plugin.messages().component("beacon.rotate", Map.of("yaw", Integer.toString(Math.round(beacon.dishYaw())))),
                List.of(plugin.messages().component("beacon.rotate-help"))));
        inventory.setItem(26, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        AirfieldBeacon beacon = plugin.beacons().byUuid(beaconUuid);
        if (beacon == null || !plugin.beacons().canConfigure(player, beacon)) return;
        switch (event.getRawSlot()) {
            case 10 -> startRename(player, beacon);
            case 12 -> plugin.beacons().update(beacon.withCategory(beacon.category().next()));
            case 14 -> changeVisibility(player, beacon);
            case 16 -> plugin.beacons().update(beacon.withYaw((beacon.dishYaw() + 45.0f) % 360.0f));
            case 26 -> player.closeInventory();
            default -> { }
        }
        if (event.getRawSlot() != 10) render(player);
    }

    private void changeVisibility(Player player, AirfieldBeacon beacon) {
        BeaconVisibility next = beacon.visibility().next();
        if (next == BeaconVisibility.PUBLIC) {
            plugin.repository().countPublicBeacons(player.getUniqueId()).thenAccept(count -> plugin.scheduler().runRegion(beacon.location(), () -> {
                if (count >= plugin.config().maxPublicBeaconsPerPlayer()) {
                    plugin.messages().send(player, "beacon-public-limit-reached", Map.of("limit", Integer.toString(count)));
                    render(player);
                    return;
                }
                plugin.beacons().update(beacon.withVisibility(next));
                render(player);
            }));
        } else plugin.beacons().update(beacon.withVisibility(next));
    }

    private void startRename(Player player, AirfieldBeacon beacon) {
        new ChatRenameSession(plugin, player, beaconUuid, (online, input) -> {
            String name = MiniMessage.miniMessage().escapeTags(input.trim());
            if (name.isEmpty()) return;
            String plainName = PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(name));
            if (plainName.codePointCount(0, plainName.length()) > 32) { plugin.messages().send(online, "rename-too-long"); return; }
            AirfieldBeacon current = plugin.beacons().byUuid(beaconUuid);
            if (current != null) plugin.scheduler().runRegion(current.location(), () -> {
                AirfieldBeacon regional = plugin.beacons().byUuid(beaconUuid);
                if (regional != null && plugin.beacons().canConfigure(online, regional)) {
                    plugin.beacons().update(regional.withName(name));
                    plugin.scheduler().runEntity(online, () -> plugin.messages().send(online, "beacon-renamed", Map.of("name", name)), () -> { });
                }
            });
        });
    }

    private net.kyori.adventure.text.Component localized(String key) { return plugin.messages().component(key); }

    private static Material categoryIcon(AirfieldBeacon beacon) {
        return switch (beacon.category()) {
            case RUNWAY -> Material.ELYTRA;
            case SEAPLANE_DOCK -> Material.OAK_BOAT;
            case HELIPAD -> Material.LIGHTNING_ROD;
            case CARGO_HUB -> Material.CHEST_MINECART;
        };
    }
}
