package de.praxios.planes.core.ui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GuiManager implements Listener {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, PraxiOSGui> openGuis = new ConcurrentHashMap<>();
    private final Map<UUID, ChatRenameSession> renameSessions = new ConcurrentHashMap<>();

    public GuiManager(PraxiOSBetterPlanesPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PraxiOSGui gui) {
        openGuis.put(player.getUniqueId(), gui);
        gui.render(player);
        gui.open(player);
    }

    public void refresh(Player player) {
        PraxiOSGui gui = openGuis.get(player.getUniqueId());
        if (gui != null) gui.render(player);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof PraxiOSGui gui)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null || event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;
        if (event.getRawSlot() != event.getSlot()) return;
        gui.onClick(player, event);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof PraxiOSGui) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof PraxiOSGui gui)) return;
        if (!(event.getPlayer() instanceof Player player)) return;
        PraxiOSGui current = openGuis.get(player.getUniqueId());
        if (current != null && current.sessionUuid().equals(gui.sessionUuid())) openGuis.remove(player.getUniqueId());
        gui.onClose(player);
    }

    public void closeAll() {
        for (UUID id : openGuis.keySet().toArray(UUID[]::new)) {
            Player player = plugin.getServer().getPlayer(id);
            if (player != null) player.closeInventory();
        }
        openGuis.clear();
        for (ChatRenameSession session : renameSessions.values()) session.cancel(false);
        renameSessions.clear();
    }

    public Map<UUID, ChatRenameSession> renameSessions() { return renameSessions; }
    public PraxiOSGui openGui(UUID player) { return openGuis.get(player); }
}
