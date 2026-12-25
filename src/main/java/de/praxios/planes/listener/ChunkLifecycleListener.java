package de.praxios.planes.listener;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.physics.PlaneManager;
import de.praxios.planes.storage.PlanePdcKeys;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ChunkLifecycleListener implements Listener {
    private final PraxiOSBetterPlanesPlugin plugin;

    public ChunkLifecycleListener(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        Map<UUID, List<Entity>> children = new HashMap<>();
        Set<UUID> rootsInEvent = new HashSet<>();
        for (Entity entity : event.getEntities()) {
            String role = entity.getPersistentDataContainer().get(plugin.pdcKeys().entityRole, PersistentDataType.STRING);
            if (PlanePdcKeys.EntityRole.ROOT.name().equals(role) && entity instanceof ItemDisplay) {
                String id = entity.getPersistentDataContainer().get(plugin.pdcKeys().planeUuid, PersistentDataType.STRING);
                try { rootsInEvent.add(UUID.fromString(id)); } catch (RuntimeException ignored) { }
            }
            String parent = entity.getPersistentDataContainer().get(plugin.pdcKeys().parentPlaneUuid, PersistentDataType.STRING);
            if (parent != null) {
                try { children.computeIfAbsent(UUID.fromString(parent), ignored -> new ArrayList<>()).add(entity); }
                catch (RuntimeException ignored) { }
            }
        }
        for (Entity entity : event.getEntities()) {
            String role = entity.getPersistentDataContainer().get(plugin.pdcKeys().entityRole, PersistentDataType.STRING);
            if (!PlanePdcKeys.EntityRole.ROOT.name().equals(role) || !(entity instanceof ItemDisplay root)) continue;
            String id = root.getPersistentDataContainer().get(plugin.pdcKeys().planeUuid, PersistentDataType.STRING);
            try {
                UUID plane = UUID.fromString(id);
                plugin.planeManager().registerLoaded(root, children.getOrDefault(plane, List.of()));
            } catch (RuntimeException exception) {
                plugin.getLogger().severe("Invalid root identity at " + root.getUniqueId() + "; entity retained and locked");
            }
        }
        for (var entry : children.entrySet()) {
            if (rootsInEvent.contains(entry.getKey()) || plugin.planeManager().byPlane(entry.getKey()) != null) continue;
            for (Entity orphan : entry.getValue()) {
                plugin.getLogger().warning("Removing orphan plane child " + orphan.getUniqueId() + " without loaded root " + entry.getKey());
                orphan.remove();
            }
        }
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) { plugin.planeManager().unloadChunk(event.getChunk()); }

    @EventHandler
    public void onWorldSave(WorldSaveEvent event) { plugin.planeManager().saveLoaded(); }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.planeManager().loadControlProfile(event.getPlayer());
        plugin.repository().countPlanes(event.getPlayer().getUniqueId());
        sendResourcePack(event);
    }

    private void sendResourcePack(PlayerJoinEvent event) {
        if (!plugin.config().resourcePackOnJoin()) return;
        String url = plugin.config().resourcePackUrl();
        String sha1 = plugin.config().resourcePackSha1();
        if (!url.startsWith("https://") || !sha1.matches("[0-9a-fA-F]{40}")) return;
        byte[] hash = new byte[20];
        for (int i = 0; i < 20; i++) hash[i] = (byte) Integer.parseInt(sha1.substring(i * 2, i * 2 + 2), 16);
        UUID id = UUID.nameUUIDFromBytes(hash);
        event.getPlayer().addResourcePack(id, url, hash, plugin.config().resourcePackPrompt(), plugin.config().resourcePackRequired());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.navigation().onQuit(event.getPlayer());
        var session = plugin.guiManager().renameSessions().get(event.getPlayer().getUniqueId());
        if (session != null) session.cancel(false);
        plugin.planeManager().cancelDisassembly(event.getPlayer());
        plugin.transfers().cancelPlayer(event.getPlayer().getUniqueId());
        for (PlaneManager.ManagedPlane managed : plugin.planeManager().loadedPlanes()) {
            var tow = plugin.planeManager().tow(managed);
            if (tow != null && tow.playerId().equals(event.getPlayer().getUniqueId())) plugin.planeManager().stopTow(managed);
            if (managed.cargo().getViewers().contains(event.getPlayer())) event.getPlayer().closeInventory();
        }
    }
}
