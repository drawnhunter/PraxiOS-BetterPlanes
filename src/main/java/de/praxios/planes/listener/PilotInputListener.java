package de.praxios.planes.listener;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.model.NametagMode;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.physics.PlaneManager;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PilotInputListener implements Listener {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, Long> lastSneak = new HashMap<>();
    private final Map<UUID, Long> confirmedExit = new HashMap<>();
    private final Map<UUID, Boolean> combinedInput = new HashMap<>();

    public PilotInputListener(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        long now = System.currentTimeMillis();
        Long previous = lastSneak.put(event.getPlayer().getUniqueId(), now);
        if (previous != null && now - previous <= 1500) confirmedExit.put(event.getPlayer().getUniqueId(), now);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        PlaneManager.ManagedPlane managed = plugin.planeManager().byEntity(event.getDismounted().getUniqueId());
        if (managed == null) return;
        PlaneInstance plane = managed.plane();
        LocationCheck height = height(player, plane);
        if (!plane.onGround() && height.aboveSafeHeight()) {
            Long confirmed = confirmedExit.remove(player.getUniqueId());
            long now = System.currentTimeMillis();
            if (confirmed == null || now - confirmed > 1500) { event.setCancelled(true); return; }
            if (plane.hasModule(UpgradeModule.EMERGENCY_PARACHUTE)) player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 15 * 20, 0, false, true));
            plugin.messages().send(player, "emergency-exit");
        }
        plugin.planeManager().onDismount(player, managed);
    }

    private static LocationCheck height(Player player, PlaneInstance plane) {
        if (player.getLocation().getWorld() != plane.root().getLocation().getWorld()) return new LocationCheck(false);
        return new LocationCheck(player.getLocation().clone().subtract(0, 2.5, 0).getBlock().isPassable());
    }

    private record LocationCheck(boolean aboveSafeHeight) { }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        PlaneManager.ManagedPlane managed = plugin.planeManager().byEntity(vehicleId(event.getPlayer()));
        if (managed == null || plugin.planeManager().pilot(managed) != event.getPlayer()) return;
        var input = event.getInput();
        var profile = plugin.planeManager().controlProfile(event.getPlayer());
        boolean throttle = profile == de.praxios.planes.model.ControlProfile.PILOT ? input.isSprint() : input.isForward();
        boolean brake = profile == de.praxios.planes.model.ControlProfile.PILOT ? input.isJump() : input.isBackward();
        if (throttle && !managed.plane().engineRunning()) plugin.planeManager().startEngine(managed, event.getPlayer());
        if (!managed.plane().onGround() || managed.plane().engineRunning() || throttle || brake) plugin.planeManager().ensureActive(managed);
        boolean combined = input.isJump() && input.isSprint();
        boolean previous = combinedInput.getOrDefault(event.getPlayer().getUniqueId(), false);
        combinedInput.put(event.getPlayer().getUniqueId(), combined);
        if (combined && !previous && !managed.plane().onGround()) plugin.planeManager().physics().toggleAutopilot(managed);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        PlaneManager.ManagedPlane managed = plugin.planeManager().byEntity(vehicleId(event.getPlayer()));
        if (managed == null) return;
        event.setCancelled(true);
        plugin.guiManager().open(event.getPlayer(), new de.praxios.planes.gui.PlaneDashboardGui(plugin, managed.plane().planeUuid()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLook(PlayerMoveEvent event) {
        if (event.getTo() == null || event.getFrom().getYaw() == event.getTo().getYaw() && event.getFrom().getPitch() == event.getTo().getPitch()) return;
        Entity target = event.getPlayer().getTargetEntity(8, false);
        if (target == null) return;
        PlaneManager.ManagedPlane managed = plugin.planeManager().byEntity(target.getUniqueId());
        if (managed != null && managed.plane().nametagMode() == NametagMode.HOVER_ONLY) managed.rig().updateNametag(managed.plane(), true);
        for (PlaneManager.ManagedPlane plane : plugin.planeManager().loadedPlanes()) {
            if (plane != managed && plane.plane().nametagMode() == NametagMode.HOVER_ONLY) plane.rig().updateNametag(plane.plane(), false);
        }
    }

    private static UUID vehicleId(Player player) {
        Entity vehicle = player.getVehicle();
        return vehicle == null ? new UUID(0,0) : vehicle.getUniqueId();
    }
}
