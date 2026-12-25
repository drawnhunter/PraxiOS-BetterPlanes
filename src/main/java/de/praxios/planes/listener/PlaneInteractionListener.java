package de.praxios.planes.listener;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.physics.PlaneManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlaneInteractionListener implements Listener {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<String, Long> interactionTimes = new ConcurrentHashMap<>();

    public PlaneInteractionListener(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        ItemStack item = event.getItem();
        if (!plugin.items().isCustom(item)) return;
        var type = plugin.items().itemType(item);
        if (type == de.praxios.planes.storage.PlanePdcKeys.ItemType.AIRFIELD_BEACON) return;
        if (type == de.praxios.planes.storage.PlanePdcKeys.ItemType.PILOT_MENU_BOOK && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            plugin.guiManager().open(event.getPlayer(), new de.praxios.planes.gui.AviationHubGui(plugin));
            return;
        }
        if ((type == de.praxios.planes.storage.PlanePdcKeys.ItemType.PLANE_KIT || type == de.praxios.planes.storage.PlanePdcKeys.ItemType.PACKED_PLANE)
                && event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            boolean denied = event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY || event.useItemInHand() == org.bukkit.event.Event.Result.DENY;
            event.setCancelled(true);
            if (denied) { plugin.messages().send(event.getPlayer(), "placement-cancelled"); return; }
            Location target = event.getClickedBlock().getRelative(event.getBlockFace()).getLocation().add(.5,0,.5);
            plugin.planeManager().place(event.getPlayer(), item.clone(), target, ignored -> { });
            return;
        }
        if (event.getAction() != Action.PHYSICAL) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractAt(PlayerInteractAtEntityEvent event) { handleEntityInteraction(event); }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event instanceof PlayerInteractAtEntityEvent) return;
        handleEntityInteraction(event);
    }

    private void handleEntityInteraction(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            if (event.getHand() != null && plugin.items().isCustom(event.getPlayer().getInventory().getItem(event.getHand()))) event.setCancelled(true);
            return;
        }
        String duplicateKey = event.getPlayer().getUniqueId() + ":" + event.getRightClicked().getUniqueId();
        long now = System.currentTimeMillis();
        Long previous = interactionTimes.put(duplicateKey, now);
        if (previous != null && now - previous < 100) { event.setCancelled(true); return; }
        PlaneManager.ManagedPlane managed = plugin.planeManager().byEntity(event.getRightClicked().getUniqueId());
        ItemStack held = event.getPlayer().getInventory().getItemInMainHand();
        if (managed == null) {
            if (plugin.items().isCustom(held)) event.setCancelled(true);
            return;
        }
        event.setCancelled(true);
        Entity vehicle = event.getPlayer().getVehicle();
        if (vehicle != null && plugin.planeManager().byEntity(vehicle.getUniqueId()) == managed) return;
        if (!plugin.planeManager().inRange(event.getPlayer(), managed, 6)) return;
        var claim = plugin.hooks().claims().canInteract(event.getPlayer(), managed.rig().root().getLocation());
        if (!claim.allowed()) { plugin.messages().send(event.getPlayer(), claim.failMessageKey()); return; }
        Player player = event.getPlayer();
        PlaneInstance plane = managed.plane();
        if (plane.disassembling()) return;
        if (player.isSneaking() && plugin.items().isWrench(held)) {
            plugin.planeManager().startDisassembly(player, managed, false); return;
        }
        if (player.isSneaking()) {
            plugin.guiManager().open(player, new de.praxios.planes.gui.PlaneDashboardGui(plugin, managed.plane().planeUuid())); return;
        }
        if (plugin.items().isWrench(held) && !plane.engineRunning()) { plugin.planeManager().repair(player, managed); return; }
        if (plugin.items().fuelValue(held, plugin.hooks().cannabis()) > 0 && !plane.engineRunning()) { plugin.planeManager().startRefuel(player, managed); return; }
        if (held.getType() == Material.LEAD && plugin.items().isPureVanillaIngredient(held) && !plane.engineRunning() && plugin.planeManager().allSeatsEmpty(managed)) {
            if (!plugin.planeManager().startTow(player, managed)) plugin.messages().send(player, "tow-unavailable");
            return;
        }
        plugin.planeManager().seat(player, managed);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageByEntityEvent event) {
        PlaneManager.ManagedPlane managed = plugin.planeManager().byEntity(event.getEntity().getUniqueId());
        if (managed == null) {
            if (!plugin.config().allowPassengerCombat() && (passenger(event.getEntity()) || passenger(event.getDamager()))) event.setCancelled(true);
            return;
        }
        event.setCancelled(true);
        if (!(event.getDamager() instanceof Player player)) return;
        if (!player.isSneaking()) {
            PlaneInstance plane = managed.plane();
            plugin.messages().send(player, "status", Map.of(
                    "name", plane.customName(), "hull", Integer.toString(percent(plane.hullHealth(), plane.maxHullHealth())),
                    "fuel", Integer.toString(percent(plane.fuelUnits(), plane.maxFuelUnits())), "class", plane.planeClass().englishName()));
            return;
        }
        if (!player.getInventory().getItemInMainHand().getType().isAir() || managed.plane().engineRunning() || !plugin.planeManager().allSeatsEmpty(managed)) return;
        Location root = managed.rig().root().getLocation();
        Vector direction = root.toVector().subtract(player.getLocation().toVector()).setY(0);
        if (direction.lengthSquared() == 0) return;
        Location target = root.clone().add(direction.normalize().multiply(.5));
        if (managed.plane().teleportPending()) return;
        managed.plane().teleportPending(true);
        managed.rig().teleport(target, managed.plane(), plugin.scheduler(), () -> managed.plane().teleportPending(false));
    }

    @EventHandler
    public void onEnvironmentalDamage(EntityDamageEvent event) {
        if (event instanceof EntityDamageByEntityEvent) return;
        if (plugin.planeManager().byEntity(event.getEntity().getUniqueId()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) plugin.planeManager().cancelDisassembly(player);
    }

    private boolean passenger(Entity entity) {
        Entity current = entity;
        while (current != null) {
            if (plugin.planeManager().byEntity(current.getUniqueId()) != null) return true;
            current = current.getVehicle();
        }
        return false;
    }

    @EventHandler public void onBlockPlace(BlockPlaceEvent event) {
        if (plugin.items().isCustom(event.getItemInHand()) && plugin.items().itemType(event.getItemInHand()) != de.praxios.planes.storage.PlanePdcKeys.ItemType.AIRFIELD_BEACON) event.setCancelled(true);
    }
    @EventHandler public void onEntityPlace(EntityPlaceEvent event) {
        Player player = event.getPlayer();
        if (player == null || event.getHand() == null) return;
        ItemStack item = player.getInventory().getItem(event.getHand());
        if (plugin.items().isCustom(item)) event.setCancelled(true);
    }
    @EventHandler public void onConsume(PlayerItemConsumeEvent event) { if (plugin.items().isCustom(event.getItem())) event.setCancelled(true); }
    @EventHandler public void onShear(PlayerShearEntityEvent event) { if (plugin.items().isCustom(event.getItem())) event.setCancelled(true); }

    private static int percent(double value, double max) { return (int) Math.round(value / max * 100); }
}
