package de.praxios.planes.gui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.bridge.PraxiOSServiceBridge;
import de.praxios.planes.core.ui.PraxiOSGui;
import de.praxios.planes.core.ui.SoundPalette;
import de.praxios.planes.model.ControlProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.Map;

public final class AviationHubGui extends PraxiOSGui {
    private static final int[] TAB_SLOTS = {2,3,5,6};
    private final PraxiOSBetterPlanesPlugin plugin;
    private final List<PraxiOSServiceBridge.ServiceTab> tabs;

    public AviationHubGui(PraxiOSBetterPlanesPlugin plugin) {
        super(plugin, GuiType.AVIATION_HUB, null, plugin.messages().component("hub.title"), 54);
        this.plugin = plugin;
        this.tabs = plugin.serviceBridge().tabs();
    }

    @Override
    public void render(Player player) {
        fill(Material.GRAY_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"));
        ItemStack black = item(Material.BLACK_STAINED_GLASS_PANE, plugin.messages().component("gui.filler"), List.of());
        for (int i = 0; i < 9; i++) {
            inventory.setItem(i, black);
            inventory.setItem(45 + i, black);
        }
        for (int i = 0; i < tabs.size() && i < TAB_SLOTS.length; i++) {
            var tab = tabs.get(i);
            inventory.setItem(TAB_SLOTS[i], item(tab.icon(), MiniMessage.miniMessage().deserialize(tab.display()),
                    tab.own() ? List.of(plugin.messages().component("hub.current-tab")) : List.of(plugin.messages().component("hub.open-tab"))));
        }
        int limit = plugin.planeManager().planeLimit(player);
        String limitText = limit < 0 ? "∞" : Integer.toString(limit);
        ItemStack profile = item(Material.PLAYER_HEAD, plugin.messages().component("hub.profile", Map.of("player", player.getName())), List.of(
                plugin.messages().component("hub.profile-control", Map.of("profile", plugin.planeManager().controlProfile(player).name())),
                plugin.messages().component("hub.profile-count", Map.of("count", Integer.toString(plugin.repository().cachedCount(player.getUniqueId())), "limit", limitText)),
                plugin.messages().component("hub.profile-action")));
        profile.editMeta(meta -> { if (meta instanceof SkullMeta skull) skull.setOwningPlayer(player); });
        inventory.setItem(4, profile);
        inventory.setItem(20, item(Material.ELYTRA, plugin.messages().component("hub.fleet"), List.of(plugin.messages().component("hub.fleet-lore"), plugin.messages().component("hub.click-open"))));
        inventory.setItem(22, item(Material.CRAFTING_TABLE, plugin.messages().component("hub.recipes"), List.of(plugin.messages().component("hub.recipes-lore"), plugin.messages().component("hub.click-open"))));
        inventory.setItem(24, item(Material.WRITTEN_BOOK, plugin.messages().component("hub.help"), List.of(plugin.messages().component("hub.help-lore"), plugin.messages().component("hub.click-read"))));
        inventory.setItem(30, item(Material.COMPASS, plugin.messages().component("hub.control"), List.of(
                plugin.messages().component("hub.control-comfort"), plugin.messages().component("hub.control-pilot"), plugin.messages().component("hub.click-toggle"))));
        inventory.setItem(31, item(Material.NOTE_BLOCK, plugin.messages().component("gui.audio-button", Map.of("mode", plugin.audio().audioMode(player).name())),
                List.of(plugin.messages().component("gui.audio-lore"))));
        boolean incoming = plugin.transfers().hasIncoming(player.getUniqueId());
        inventory.setItem(32, item(Material.WRITABLE_BOOK, plugin.messages().component("hub.transfer"), List.of(
                plugin.messages().component(incoming ? "hub.transfer-pending" : "hub.transfer-none"),
                plugin.messages().component("hub.transfer-action"))));
        inventory.setItem(33, item(Material.COMPASS, plugin.messages().component("beacon.nav-button"), List.of(plugin.messages().component("beacon.nav-lore"))));
        inventory.setItem(49, item(Material.BARRIER, plugin.messages().component("gui.close"), List.of()));
    }

    @Override
    public void onClick(Player player, InventoryClickEvent event) {
        int slot = event.getRawSlot();
        for (int i = 0; i < tabs.size() && i < TAB_SLOTS.length; i++) {
            if (TAB_SLOTS[i] == slot && !tabs.get(i).own()) tabs.get(i).opener().accept(player);
        }
        switch (slot) {
            case 4 -> plugin.items().give(player, plugin.items().createPilotBook());
            case 20 -> plugin.guiManager().open(player, new FleetOverviewGui(plugin, player.getUniqueId(), false));
            case 22 -> plugin.guiManager().open(player, new RecipeCatalogGui(plugin));
            case 24 -> player.openBook(plugin.items().createHelpBook());
            case 30 -> {
                ControlProfile next = plugin.planeManager().controlProfile(player) == ControlProfile.COMFORT ? ControlProfile.PILOT : ControlProfile.COMFORT;
                plugin.planeManager().controlProfile(player, next);
                plugin.messages().send(player, "control-saved", Map.of("profile", next.name()));
            }
            case 31 -> plugin.audio().cycle(player);
            case 33 -> plugin.guiManager().open(player, new de.praxios.planes.gui.BeaconNavigationGui(plugin));
            case 32 -> {
                if (right(event.getClick())) plugin.transfers().deny(player);
                else plugin.transfers().accept(player);
            }
            case 49 -> player.closeInventory();
            default -> { }
        }
        if (slot != 20 && slot != 22 && slot != 24 && slot != 33 && slot != 49) {
            SoundPalette.click(player);
            render(player);
        }
    }
}
