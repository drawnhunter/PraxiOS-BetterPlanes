package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.scheduler.ScheduledTaskHandle;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.PlaneInstance;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.Hopper;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class HangarDockManager implements Listener {
    private static final class DockTask {
        private ScheduledTaskHandle handle;
        private int idlePasses;
    }

    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, DockTask> tasks = new ConcurrentHashMap<>();

    public HangarDockManager(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    public void wake(PlaneManager.ManagedPlane managed) {
        if (!plugin.isEnabled() || managed == null || !canRun(managed.plane())) return;
        UUID id = managed.plane().planeUuid();
        DockTask task = tasks.computeIfAbsent(id, ignored -> new DockTask());
        task.idlePasses = 0;
        if (task.handle == null || task.handle.isCancelled()) {
            task.handle = plugin.scheduler().repeatEntity(managed.rig().root(), () -> tick(managed), plugin.config().dockTickInterval(), () -> stop(managed));
        }
    }

    public void stop(PlaneManager.ManagedPlane managed) {
        if (managed == null) return;
        DockTask task = tasks.remove(managed.plane().planeUuid());
        if (task != null && task.handle != null) task.handle.cancel();
    }

    public void shutdown() {
        for (DockTask task : tasks.values()) if (task.handle != null) task.handle.cancel();
        tasks.clear();
    }

    private boolean canRun(PlaneInstance plane) {
        return plugin.config().hangarDockEnabled() && !plane.engineRunning() && plane.onGround() && !plane.disassembling();
    }

    private void tick(PlaneManager.ManagedPlane managed) {
        if (!canRun(managed.plane())) { stop(managed); return; }
        Player actor = Bukkit.getPlayer(managed.plane().ownerUuid());
        if (actor == null || !actor.isOnline() || !plugin.hooks().claims().canInteract(actor, managed.rig().root().getLocation()).allowed()) {
            stop(managed);
            return;
        }
        boolean transferred = transferCycle(managed, actor);
        DockTask task = tasks.get(managed.plane().planeUuid());
        if (task == null) return;
        if (transferred) task.idlePasses = 0;
        else if (++task.idlePasses >= 3) stop(managed);
    }

    private boolean transferCycle(PlaneManager.ManagedPlane managed, Player actor) {
        Location center = managed.rig().root().getLocation();
        int radius = managed.plane().planeClass() == PlaneClass.CARGO_TWIN ? plugin.config().dockScanRadiusCargoTwin() : plugin.config().dockScanRadiusDefault();
        Map<Location, Boolean> inboundIron = new HashMap<>();
        for (int x = center.getBlockX() - radius; x <= center.getBlockX() + radius; x++)
            for (int y = center.getBlockY() - 2; y <= center.getBlockY() + 2; y++)
                for (int z = center.getBlockZ() - radius; z <= center.getBlockZ() + radius; z++) {
                    Block block = center.getWorld().getBlockAt(x, y, z);
                    if (block.getType() != Material.HOPPER || !Bukkit.isOwnedByCurrentRegion(block)) continue;
                    if (!(block.getBlockData() instanceof org.bukkit.block.data.type.Hopper hopperData) || !hopperData.isEnabled()) continue;
                    if (!plugin.hooks().claims().canInteract(actor, block.getLocation()).allowed()) continue;
                    org.bukkit.block.data.Directional directional = (org.bukkit.block.data.Directional) hopperData;
                    Block target = block.getRelative(directional.getFacing());
                    if (target.getType() == Material.IRON_BLOCK) inboundIron.put(target.getLocation(), true);
                }
        boolean transferred = false;
        for (int x = center.getBlockX() - radius; x <= center.getBlockX() + radius; x++)
            for (int y = center.getBlockY() - 2; y <= center.getBlockY() + 2; y++)
                for (int z = center.getBlockZ() - radius; z <= center.getBlockZ() + radius; z++) {
                    Block block = center.getWorld().getBlockAt(x, y, z);
                    if (block.getType() != Material.HOPPER || !Bukkit.isOwnedByCurrentRegion(block)) continue;
                    if (!(block.getBlockData() instanceof org.bukkit.block.data.type.Hopper hopperData) || !hopperData.isEnabled()) continue;
                    if (!plugin.hooks().claims().canInteract(actor, block.getLocation()).allowed()) continue;
                    Hopper hopper = (Hopper) block.getState();
                    org.bukkit.block.data.Directional directional = (org.bukkit.block.data.Directional) hopperData;
                    Block target = block.getRelative(directional.getFacing());
                    if (isCopperDockBlock(target.getType())) transferred |= refuel(managed, hopper);
                    else if (target.getType() == Material.IRON_BLOCK) transferred |= loadCargo(managed, hopper);
                    else if (isUnloadingDock(block, center, inboundIron) && unloadCargo(managed, hopper)) transferred = true;
                }
        if (transferred) {
            plugin.planeManager().saveCargo(managed);
            plugin.planeManager().updateVisual(managed);
            plugin.repository().savePlane(managed.plane(), false);
        }
        return transferred;
    }

    private boolean refuel(PlaneManager.ManagedPlane managed, Hopper hopper) {
        PlaneInstance plane = managed.plane();
        double free = plane.maxFuelUnits() - plane.fuelUnits();
        if (free <= 0) return false;
        for (int slot = 0; slot < hopper.getInventory().getSize(); slot++) {
            ItemStack stack = hopper.getInventory().getItem(slot);
            if (stack == null) continue;
            int value = plugin.items().fuelValue(stack, plugin.hooks().cannabis());
            if (value <= 0 || value >= 500 && free < value * .5) continue;
            plane.fuelUnits(Math.min(plane.maxFuelUnits(), plane.fuelUnits() + value));
            hopper.getInventory().setItem(slot, stack.getAmount() == 1 ? null : subtract(stack, 1));
            particles(managed, hopper.getLocation(), Particle.FLAME);
            return true;
        }
        return false;
    }

    private boolean loadCargo(PlaneManager.ManagedPlane managed, Hopper hopper) {
        if (managed.plane().disassembling() || managed.plane().cargoLocked()) return false;
        for (int slot = 0; slot < hopper.getInventory().getSize(); slot++) {
            ItemStack stack = hopper.getInventory().getItem(slot);
            if (stack == null || plugin.items().isProtectedStorageItem(stack)) continue;
            int accepted = transfer(hopper.getInventory(), managed.cargo(), slot, plugin.config().dockItemsPerCycle());
            if (accepted > 0) {
                particles(managed, hopper.getLocation(), Particle.CRIT);
                return true;
            }
        }
        return false;
    }

    private boolean unloadCargo(PlaneManager.ManagedPlane managed, Hopper hopper) {
        if (managed.plane().cargoLocked()) return false;
        for (int slot = 0; slot < managed.cargo().getSize(); slot++) {
            ItemStack stack = managed.cargo().getItem(slot);
            if (stack == null) continue;
            int accepted = transfer(managed.cargo(), hopper.getInventory(), slot, plugin.config().dockItemsPerCycle());
            if (accepted > 0) {
                particles(managed, hopper.getLocation(), Particle.CLOUD);
                return true;
            }
        }
        return false;
    }

    private static int transfer(Inventory source, Inventory destination, int slot, int maximum) {
        ItemStack sourceStack = source.getItem(slot);
        if (sourceStack == null) return 0;
        ItemStack moved = sourceStack.clone();
        moved.setAmount(Math.min(maximum, sourceStack.getAmount()));
        int offered = moved.getAmount();
        Map<Integer, ItemStack> left = destination.addItem(moved);
        int remaining = left.values().stream().mapToInt(ItemStack::getAmount).sum();
        int accepted = offered - remaining;
        if (accepted <= 0) return 0;
        source.setItem(slot, sourceStack.getAmount() == accepted ? null : subtract(sourceStack, accepted));
        return accepted;
    }

    private static ItemStack subtract(ItemStack stack, int amount) {
        ItemStack result = stack.clone();
        result.setAmount(result.getAmount() - amount);
        return result;
    }

    private static boolean isUnloadingDock(Block hopper, Location center, Map<Location, Boolean> inboundIron) {
        int dx = hopper.getX() - center.getBlockX();
        int dy = hopper.getY() - center.getBlockY();
        int dz = hopper.getZ() - center.getBlockZ();
        if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2 && dy >= -2 && dy <= 0) {
            Block above = hopper.getRelative(org.bukkit.block.BlockFace.UP);
            if (above.isEmpty() || above.isPassable() && !above.isLiquid()) return true;
        }
        Block above = hopper.getRelative(org.bukkit.block.BlockFace.UP);
        return above.getType() == Material.IRON_BLOCK && !inboundIron.containsKey(above.getLocation());
    }

    public static boolean isCopperDockBlock(Material material) {
        return switch (material) {
            case COPPER_BLOCK, CUT_COPPER, EXPOSED_COPPER, WEATHERED_COPPER, OXIDIZED_COPPER,
                    EXPOSED_CUT_COPPER, WEATHERED_CUT_COPPER, OXIDIZED_CUT_COPPER,
                    WAXED_COPPER_BLOCK, WAXED_CUT_COPPER, WAXED_EXPOSED_COPPER, WAXED_WEATHERED_COPPER,
                    WAXED_OXIDIZED_COPPER, WAXED_EXPOSED_CUT_COPPER, WAXED_WEATHERED_CUT_COPPER, WAXED_OXIDIZED_CUT_COPPER -> true;
            default -> false;
        };
    }

    private static void particles(PlaneManager.ManagedPlane managed, Location from, Particle particle) {
        Location target = managed.rig().root().getLocation().add(0, .45, 0);
        target.getWorld().spawnParticle(particle, from.clone().add(.5, .6, .5), 3, .15, .15, .15, .01);
        target.getWorld().spawnParticle(particle, target, 3, .2, .2, .2, .01);
    }

    @EventHandler
    public void onDockBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Material type = event.getClickedBlock().getType();
        if (type != Material.IRON_BLOCK && !isCopperDockBlock(type)) return;
        PlaneManager.ManagedPlane nearest = null;
        double distance = 36;
        for (PlaneManager.ManagedPlane managed : plugin.planeManager().loadedPlanes()) {
            if (!canRun(managed.plane()) || managed.rig().root().getWorld() != event.getClickedBlock().getWorld()) continue;
            double current = managed.rig().root().getLocation().distanceSquared(event.getClickedBlock().getLocation());
            if (current <= distance) { nearest = managed; distance = current; }
        }
        if (nearest != null) wake(nearest);
    }
}
