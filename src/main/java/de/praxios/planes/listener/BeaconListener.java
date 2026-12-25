package de.praxios.planes.listener;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.gui.BeaconConfigGui;
import de.praxios.planes.model.AirfieldBeacon;
import de.praxios.planes.storage.PlanePdcKeys;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Map;

public final class BeaconListener implements Listener {
    private final PraxiOSBetterPlanesPlugin plugin;

    public BeaconListener(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (plugin.items().itemType(event.getItemInHand()) != PlanePdcKeys.ItemType.AIRFIELD_BEACON) return;
        if (!plugin.config().beaconsEnabled() || !plugin.config().worldEnabled(event.getBlockPlaced().getWorld().getName())) {
            event.setCancelled(true);
            plugin.messages().send(event.getPlayer(), "world-disabled");
            return;
        }
        var claim = plugin.hooks().claims().canPlace(event.getPlayer(), event.getBlockPlaced().getLocation());
        if (!claim.allowed()) {
            event.setCancelled(true);
            plugin.messages().send(event.getPlayer(), claim.failMessageKey());
            return;
        }
        Block above = event.getBlockPlaced().getRelative(BlockFace.UP);
        if (!above.isEmpty() && (!above.isPassable() || above.isLiquid())) {
            event.setCancelled(true);
            plugin.messages().send(event.getPlayer(), "beacon-space-required");
            return;
        }
        Block block = event.getBlockPlaced();
        if (!(block.getBlockData() instanceof Directional directional)) {
            event.setCancelled(true);
            return;
        }
        directional.setFacing(BlockFace.UP);
        block.setBlockData(directional);
        plugin.beacons().create(event.getPlayer(), block.getLocation());
        refreshLater(block);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block moving : event.getBlocks()) {
            if (plugin.beacons().byBlock(moving) != null) { event.setCancelled(true); return; }
        }
        AirfieldBeacon beacon = plugin.beacons().byBlock(event.getBlock());
        if (beacon == null) return;
        Block above = event.getBlock().getRelative(BlockFace.UP);
        if (!above.isEmpty() && (!above.isPassable() || above.isLiquid())) { event.setCancelled(true); return; }
        plugin.beacons().setActive(beacon.uuid(), true);
        refreshLater(event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block moving : event.getBlocks()) {
            if (plugin.beacons().byBlock(moving) != null) { event.setCancelled(true); return; }
        }
        AirfieldBeacon beacon = plugin.beacons().byBlock(event.getBlock());
        if (beacon == null) return;
        plugin.beacons().setActive(beacon.uuid(), false);
        plugin.navigation().onBeaconLost(beacon.uuid());
        refreshLater(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent event) {
        AirfieldBeacon beacon = plugin.beacons().byBlock(event.getBlock());
        if (beacon != null) refreshLater(event.getBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        AirfieldBeacon beacon = plugin.beacons().byBlock(event.getClickedBlock());
        if (beacon == null) return;
        if (event.getPlayer().isSneaking() && isRedstoneAttachment(event.getItem().getType())) return;
        event.setCancelled(true);
        if (plugin.beacons().canConfigure(event.getPlayer(), beacon)) plugin.guiManager().open(event.getPlayer(), new BeaconConfigGui(plugin, beacon.uuid()));
        else plugin.messages().actionbar(event.getPlayer(), plugin.messages().component(beacon.active() ? "beacon.status-online" : "beacon.status-offline", Map.of("name", beacon.name())));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDishInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof ItemDisplay display)) return;
        AirfieldBeacon beacon = plugin.beacons().byDish(display);
        if (beacon == null) return;
        event.setCancelled(true);
        if (plugin.beacons().canConfigure(event.getPlayer(), beacon)) plugin.guiManager().open(event.getPlayer(), new BeaconConfigGui(plugin, beacon.uuid()));
        else plugin.messages().actionbar(event.getPlayer(), plugin.messages().component(beacon.active() ? "beacon.status-online" : "beacon.status-offline", Map.of("name", beacon.name())));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        AirfieldBeacon beacon = plugin.beacons().byBlock(event.getBlock());
        if (beacon == null) return;
        event.setCancelled(true);
        if (!plugin.beacons().canConfigure(event.getPlayer(), beacon)) return;
        var claim = plugin.hooks().claims().canInteract(event.getPlayer(), event.getBlock().getLocation());
        if (!claim.allowed()) { plugin.messages().send(event.getPlayer(), claim.failMessageKey()); return; }
        event.setDropItems(false);
        Block base = beacon.location().getBlock();
        base.getRelative(BlockFace.UP).setType(Material.AIR);
        base.setType(Material.AIR);
        plugin.beacons().remove(beacon.uuid());
        base.getWorld().dropItemNaturally(base.getLocation().add(.5, 0, .5), plugin.items().createAirfieldBeacon());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) { event.blockList().removeIf(block -> plugin.beacons().byBlock(block) != null); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) { event.blockList().removeIf(block -> plugin.beacons().byBlock(block) != null); }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) { plugin.beacons().loadChunk(event.getChunk()); }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) { plugin.beacons().unloadChunk(event.getChunk()); }

    private void refreshLater(Block block) {
        AirfieldBeacon beacon = plugin.beacons().byBlock(block);
        if (beacon != null) plugin.scheduler().runRegionLater(block.getLocation(), () -> plugin.beacons().refresh(beacon.uuid()), 2);
    }

    private static boolean isRedstoneAttachment(Material material) {
        return material == Material.LEVER || material == Material.REDSTONE_TORCH || material == Material.REDSTONE || material.name().endsWith("_BUTTON");
    }
}
