package de.praxios.planes.physics;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.config.ConfigManager;
import de.praxios.planes.core.scheduler.ScheduledTaskHandle;
import de.praxios.planes.core.trust.AccessMode;
import de.praxios.planes.core.trust.TrustEntry;
import de.praxios.planes.core.trust.TrustPermission;
import de.praxios.planes.model.ControlProfile;
import de.praxios.planes.model.CraftPartType;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.model.WoodStyle;
import de.praxios.planes.render.PlaneDisplayRig;
import de.praxios.planes.storage.PlanePdcKeys;
import de.praxios.planes.storage.PlanePdcSerializer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class PlaneManager {
    public static final class CargoHolder implements InventoryHolder {
        private final UUID planeUuid;
        private Inventory inventory;
        private CargoHolder(UUID planeUuid) { this.planeUuid = planeUuid; }
        @Override public @NotNull Inventory getInventory() { return inventory; }
        public UUID planeUuid() { return planeUuid; }
    }

    public static final class ManagedPlane {
        private final PlaneInstance plane;
        private final PlaneDisplayRig rig;
        private final CargoHolder cargoHolder;
        private final Map<UUID, TrustEntry> trust = new LinkedHashMap<>();
        private volatile boolean conflict;

        private ManagedPlane(PlaneInstance plane, PlaneDisplayRig rig, Component title) {
            this.plane = plane;
            this.rig = rig;
            this.cargoHolder = new CargoHolder(plane.planeUuid());
            this.cargoHolder.inventory = Bukkit.createInventory(cargoHolder, plane.planeClass().inventorySize(), title);
        }
        public PlaneInstance plane() { return plane; }
        public PlaneDisplayRig rig() { return rig; }
        public Inventory cargo() { return cargoHolder.inventory; }
        public CargoHolder cargoHolder() { return cargoHolder; }
        public Map<UUID, TrustEntry> trust() { return trust; }
        public boolean conflict() { return conflict; }
    }

    private static final class Disassembly {
        private final UUID actor;
        private final Location origin;
        private final double hull;
        private int remaining;
        private ScheduledTaskHandle task;
        private Disassembly(UUID actor, Location origin, double hull, int remaining) {
            this.actor = actor; this.origin = origin; this.hull = hull; this.remaining = remaining;
        }
    }

    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, ManagedPlane> planes = new ConcurrentHashMap<>();
    private final Map<UUID, ManagedPlane> entities = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> pilots = new ConcurrentHashMap<>();
    private final Map<UUID, ControlProfile> controlProfiles = new ConcurrentHashMap<>();
    private final Map<UUID, Disassembly> disassemblies = new ConcurrentHashMap<>();
    private final Map<UUID, PlaneTowSession> towSessions = new ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTaskHandle> refuelTasks = new ConcurrentHashMap<>();
    private final Set<UUID> pendingPlacements = ConcurrentHashMap.newKeySet();
    private final Map<UUID, UUID> duplicateRoots = new ConcurrentHashMap<>();
    private final Set<UUID> duplicateLogs = ConcurrentHashMap.newKeySet();
    private final FlightPhysicsEngine physics;
    private volatile boolean shuttingDown;

    public PlaneManager(PraxiOSBetterPlanesPlugin plugin) {
        this.plugin = plugin;
        this.physics = new FlightPhysicsEngine(plugin, this);
    }

    public void place(Player player, ItemStack expected, Location target, Consumer<Boolean> completion) {
        if (!pendingPlacements.add(player.getUniqueId())) return;
        if (!plugin.repository().isReady()) {
            pendingPlacements.remove(player.getUniqueId());
            plugin.messages().send(player, "placement-storage");
            completion.accept(false);
            return;
        }
        PlanePdcKeys.ItemType itemType = plugin.items().itemType(expected);
        if (itemType != PlanePdcKeys.ItemType.PLANE_KIT && itemType != PlanePdcKeys.ItemType.PACKED_PLANE) {
            pendingPlacements.remove(player.getUniqueId()); completion.accept(false); return;
        }
        java.util.concurrent.CompletableFuture<Boolean> preparation;
        if (itemType == PlanePdcKeys.ItemType.PACKED_PLANE) {
            UUID id = packedUuid(expected);
            if (id == null || planes.containsKey(id)) {
                pendingPlacements.remove(player.getUniqueId()); plugin.messages().send(player, "not-found"); completion.accept(false); return;
            }
            preparation = plugin.repository().claimPacked(id);
        } else {
            int limit = planeLimit(player);
            preparation = plugin.repository().countPlanes(player.getUniqueId()).thenApply(count -> limit < 0 || count < limit);
        }
        preparation.thenAccept(allowed -> plugin.scheduler().runRegion(target, () -> {
            if (!allowed) {
                plugin.messages().send(player, itemType == PlanePdcKeys.ItemType.PLANE_KIT ? "plane-limit" : "not-found");
                finishPlacement(player, completion, false); return;
            }
            if (!sameItem(player.getInventory().getItemInMainHand(), expected) && !sameItem(player.getInventory().getItemInOffHand(), expected)) {
                restorePackedClaim(expected); finishPlacement(player, completion, false); return;
            }
            var validation = plugin.placementValidator().validate(player, target, expected);
            if (!validation.valid()) {
                plugin.messages().send(player, validation.failMessageKey());
                restorePackedClaim(expected); finishPlacement(player, completion, false); return;
            }
            ManagedPlane managed = null;
            try {
                PlaneInstance plane = planeFromItem(expected, player);
                PlaneDisplayRig rig = PlaneDisplayRig.create(plane, validation.spawnLocation(), plugin.pdcKeys(), type -> plugin.config().settings(type).customModelData());
                plane.yaw(validation.spawnLocation().getYaw());
                plane.root(rig.root());
                managed = new ManagedPlane(plane, rig, plugin.messages().component("gui.cargo", Map.of("name", plane.customName())));
                loadCargo(managed);
                plugin.pdcSerializer().writeRoot(plane, rig.root());
                register(managed);
                consumeOne(player, expected);
                ManagedPlane completed = managed;
                plugin.repository().savePlane(plane, false).thenAccept(ignored -> plugin.scheduler().runEntity(rig.root(), () -> {
                    audit(completed, player.getName(), "PLACED");
                    plugin.messages().send(player, "placed", Map.of("name", plane.customName()));
                    finishPlacement(player, completion, true);
                }, () -> finishPlacement(player, completion, true))).exceptionally(error -> {
                    plugin.scheduler().runEntity(rig.root(), () -> {
                        ItemStack returned = expected.clone();
                        returned.setAmount(1);
                        if (player.isOnline()) plugin.items().give(player, returned);
                        else rig.root().getWorld().dropItemNaturally(rig.root().getLocation(), returned);
                        unregister(completed); rig.remove(); restorePackedClaim(expected); finishPlacement(player, completion, false);
                    }, () -> { });
                    return null;
                });
            } catch (Exception exception) {
                if (managed != null) { unregister(managed); managed.rig().remove(); }
                plugin.getLogger().warning("Placement failed safely: " + exception.getClass().getSimpleName() + ": " + exception.getMessage());
                restorePackedClaim(expected); finishPlacement(player, completion, false);
            }
        })).exceptionally(error -> {
            finishPlacement(player, completion, false);
            return null;
        });
    }

    private void finishPlacement(Player player, Consumer<Boolean> completion, boolean result) {
        pendingPlacements.remove(player.getUniqueId());
        completion.accept(result);
    }

    private void restorePackedClaim(ItemStack item) {
        if (plugin.items().itemType(item) == PlanePdcKeys.ItemType.PACKED_PLANE) {
            UUID id = packedUuid(item);
            if (id != null) plugin.repository().setPackedStatus(id, true);
        }
    }

    private PlaneInstance planeFromItem(ItemStack item, Player player) throws PlanePdcSerializer.DataException {
        PlaneClass type = plugin.items().planeClass(item);
        ConfigManager.ClassSettings settings = plugin.config().settings(type);
        UUID id = plugin.items().itemType(item) == PlanePdcKeys.ItemType.PACKED_PLANE ? packedUuid(item) : UUID.randomUUID();
        UUID owner = player.getUniqueId();
        String ownerName = player.getName();
        String customName = type.englishName();
        if (plugin.items().itemType(item) == PlanePdcKeys.ItemType.PACKED_PLANE) {
            var pdc = item.getItemMeta().getPersistentDataContainer();
            owner = UUID.fromString(pdc.get(plugin.pdcKeys().ownerUuid, PersistentDataType.STRING));
            ownerName = pdc.getOrDefault(plugin.pdcKeys().ownerName, PersistentDataType.STRING, owner.toString());
            customName = pdc.getOrDefault(plugin.pdcKeys().customName, PersistentDataType.STRING, customName);
        }
        PlaneInstance plane = new PlaneInstance(id, null, type, owner, ownerName, customName, settings.maxHull(), settings.maxHull(), settings.maxFuel());
        plane.woodStyle(plugin.items().woodStyle(item));
        plane.wingDye(plugin.items().wingDye(item));
        if (plugin.items().itemType(item) == PlanePdcKeys.ItemType.PACKED_PLANE) {
            plugin.pdcSerializer().applyPacked(plane, item);
            applyModuleCapacity(plane);
        }
        return plane;
    }

    private static UUID packedUuid(ItemStack item) {
        try {
            var plugin = PraxiOSBetterPlanesPlugin.getInstance();
            return UUID.fromString(item.getItemMeta().getPersistentDataContainer().get(plugin.pdcKeys().planeUuid, PersistentDataType.STRING));
        } catch (RuntimeException exception) { return null; }
    }

    private static boolean sameItem(ItemStack first, ItemStack second) { return first != null && first.isSimilar(second); }

    private static void consumeOne(Player player, ItemStack expected) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!sameItem(hand, expected)) {
            hand = player.getInventory().getItemInOffHand();
            if (hand.getAmount() <= 1) player.getInventory().setItemInOffHand(null);
            else { hand = hand.clone(); hand.setAmount(hand.getAmount() - 1); player.getInventory().setItemInOffHand(hand); }
        } else if (hand.getAmount() <= 1) player.getInventory().setItemInMainHand(null);
        else { hand = hand.clone(); hand.setAmount(hand.getAmount() - 1); player.getInventory().setItemInMainHand(hand); }
    }

    public ManagedPlane registerLoaded(ItemDisplay root, List<Entity> children) {
        if (shuttingDown) return null;
        UUID knownConflict = duplicateRoots.get(root.getUniqueId());
        if (knownConflict != null) {
            ManagedPlane duplicate = planes.get(knownConflict);
            if (duplicate != null) duplicate.conflict = true;
            return null;
        }
        try {
            PlaneInstance plane = plugin.pdcSerializer().readRoot(root);
            ManagedPlane duplicate = planes.get(plane.planeUuid());
            if (duplicate != null) {
                if (duplicate.rig().root().getUniqueId().equals(root.getUniqueId())) return duplicate;
                duplicate.conflict = true;
                duplicateRoots.put(root.getUniqueId(), plane.planeUuid());
                if (duplicateLogs.add(plane.planeUuid())) {
                    plugin.getLogger().severe("Duplicate plane roots for " + plane.planeUuid() + "; both roots are locked, none deleted");
                }
                return null;
            }
            PlaneDisplayRig rig = PlaneDisplayRig.adopt(root, plugin.pdcKeys(), type -> plugin.config().settings(type).customModelData());
            ManagedPlane managed = new ManagedPlane(plane, rig, plugin.messages().component("gui.cargo", Map.of("name", plane.customName())));
            for (Entity child : children) rig.adoptChild(child, plane);
            rig.ensureComplete(plane);
            loadCargo(managed);
            register(managed);
            rig.apply(plane);
            plugin.repository().savePlane(plane, false);
            loadTrust(managed);
            return managed;
        } catch (Exception exception) {
            plugin.getLogger().severe("Plane " + root.getUniqueId() + " locked after load error: " + exception.getMessage());
            return null;
        }
    }

    private void loadCargo(ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        int slots = plugin.config().settings(plane.planeClass()).cargoSlots();
        try {
            ItemStack[] decoded = plugin.pdcSerializer().decodeCargo(plane.cargoBytes(), slots);
            for (int i = 0; i < slots; i++) managed.cargo().setItem(i, decoded[i]);
            plane.cargoUnlock();
        } catch (PlanePdcSerializer.DataException exception) {
            plane.cargoLock(exception.getMessage());
            plugin.getLogger().severe("Cargo locked for " + plane.planeUuid() + ": " + exception.getMessage());
        }
        if (plane.planeClass() == PlaneClass.GYROCOPTER) {
            ItemStack blocked = ItemStack.of(Material.BLACK_STAINED_GLASS_PANE);
            blocked.editMeta(meta -> meta.displayName(Component.text(" ")));
            for (int i = 6; i < 9; i++) managed.cargo().setItem(i, blocked);
        }
    }

    public void saveCargo(ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        if (plane.cargoLocked() || plane.root() == null || !plane.root().isValid()) return;
        int slots = plugin.config().settings(plane.planeClass()).cargoSlots();
        try {
            plane.cargoBytes(plugin.pdcSerializer().encodeCargo(managed.cargo().getContents(), slots));
            plugin.pdcSerializer().writeRoot(plane, plane.root());
        } catch (PlanePdcSerializer.DataException exception) {
            plane.cargoLock(exception.getMessage());
            plugin.getLogger().severe("Cargo write locked for " + plane.planeUuid() + ": " + exception.getMessage());
        }
    }

    public boolean cargoEmpty(ManagedPlane managed) {
        int slots = plugin.config().settings(managed.plane().planeClass()).cargoSlots();
        for (int i = 0; i < slots; i++) {
            ItemStack item = managed.cargo().getItem(i);
            if (item != null && !item.getType().isAir()) return false;
        }
        return true;
    }

    public boolean openCargo(Player player, ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        if (managed.conflict() || plane.disassembling() || plane.cargoLocked()) { plugin.messages().send(player, "cargo-locked"); return false; }
        if (!hasPermission(player, managed, TrustPermission.CARGO_ACCESS)) { plugin.messages().send(player, "cargo-no-access"); return false; }
        player.openInventory(managed.cargo());
        return true;
    }

    public void closeCargoViewers(ManagedPlane managed) {
        for (var viewer : List.copyOf(managed.cargo().getViewers())) if (viewer instanceof Player player) player.closeInventory();
    }

    public void register(ManagedPlane managed) {
        planes.put(managed.plane().planeUuid(), managed);
        entities.put(managed.rig().root().getUniqueId(), managed);
        for (Entity entity : managed.rig().allChildren()) entities.put(entity.getUniqueId(), managed);
    }

    public void unregister(ManagedPlane managed) {
        UUID plane = managed.plane().planeUuid();
        plugin.audio().forget(managed);
        plugin.navigation().off(managed);
        plugin.dock().stop(managed);
        planes.remove(plane, managed);
        entities.entrySet().removeIf(entry -> entry.getValue() == managed);
        pilots.entrySet().removeIf(entry -> entry.getValue().equals(plane));
    }

    public ManagedPlane byEntity(UUID entity) { return entities.get(entity); }
    public ManagedPlane byPlane(UUID plane) { return planes.get(plane); }
    public Collection<ManagedPlane> loadedPlanes() { return List.copyOf(planes.values()); }

    public void unloadChunk(Chunk chunk) {
        for (ManagedPlane managed : loadedPlanes()) {
            Location location = managed.rig().root().getLocation();
            if (location.getWorld() != chunk.getWorld() || location.getBlockX() >> 4 != chunk.getX() || location.getBlockZ() >> 4 != chunk.getZ()) continue;
            cancelDisassembly(managed, false);
            stopEngine(managed);
            stopTow(managed);
            closeCargoViewers(managed);
            saveCargo(managed);
            plugin.pdcSerializer().writeRoot(managed.plane(), managed.rig().root());
            plugin.repository().savePlane(managed.plane(), false);
            unregister(managed);
        }
    }

    public void saveLoaded() {
        for (ManagedPlane managed : loadedPlanes()) {
            saveCargo(managed);
            plugin.pdcSerializer().writeRoot(managed.plane(), managed.rig().root());
            plugin.repository().savePlane(managed.plane(), false);
        }
    }

    public void shutdown() {
        shuttingDown = true;
        for (ManagedPlane managed : loadedPlanes()) {
            cancelDisassembly(managed, false);
            stopEngine(managed);
            stopTow(managed);
            closeCargoViewers(managed);
            saveCargo(managed);
            plugin.pdcSerializer().writeRoot(managed.plane(), managed.rig().root());
            plugin.repository().savePlane(managed.plane(), false);
        }
        for (ScheduledTaskHandle handle : refuelTasks.values()) handle.cancel();
        refuelTasks.clear();
        plugin.dock().shutdown();
        controlProfiles.clear();
        duplicateRoots.clear();
        duplicateLogs.clear();
    }

    public boolean hasPermission(Player player, ManagedPlane managed, TrustPermission permission) {
        PlaneInstance plane = managed.plane();
        if (plane.ownerUuid().equals(player.getUniqueId())) return true;
        if (managed.conflict()) return false;
        TrustEntry entry = managed.trust().get(player.getUniqueId());
        if (entry != null && entry.has(permission)) return true;
        if (permission == TrustPermission.PASSENGER && entry != null && entry.has(TrustPermission.CO_PILOT)) return true;
        if (plane.accessMode() == AccessMode.PUBLIC && permission == TrustPermission.PASSENGER) return true;
        if (plane.accessMode() == AccessMode.CLAN_VILLAGE && (permission == TrustPermission.CO_PILOT || permission == TrustPermission.PASSENGER)) {
            return plugin.hooks().claims().canClanAccess(player, plane.root().getLocation());
        }
        return false;
    }

    public boolean isOwner(Player player, ManagedPlane managed) { return managed.plane().ownerUuid().equals(player.getUniqueId()); }
    public boolean isAdmin(Player player) { return player.hasPermission("praxios.planes.admin"); }

    public boolean inRange(Player player, ManagedPlane managed, double range) {
        if (managed == null || managed.conflict() || !managed.rig().root().isValid()) return false;
        Location root = managed.rig().root().getLocation();
        Location playerLocation = player.getLocation();
        if (root.getWorld() != playerLocation.getWorld()) return false;
        return root.distanceSquared(playerLocation) <= range * range;
    }

    public boolean seat(Player player, ManagedPlane managed) {
        if (managed.conflict() || managed.plane().disassembling()) return false;
        Entity vehicle = player.getVehicle();
        if (vehicle != null && byEntity(vehicle.getUniqueId()) != null) return false;
        var seats = managed.rig().seats();
        ItemDisplay pilotSeat = seats.get(0);
        if (pilotSeat != null && hasPermission(player, managed, TrustPermission.CO_PILOT) && !hasPlayer(pilotSeat)) {
            if (pilotSeat.addPassenger(player)) {
                pilots.put(player.getUniqueId(), managed.plane().planeUuid());
                loadControlProfile(player);
                var input = player.getCurrentInput();
                boolean throttle = controlProfile(player) == ControlProfile.PILOT ? input.isSprint() : input.isForward();
                if (throttle && !managed.plane().engineRunning()) startEngine(managed, player);
                return true;
            }
        }
        for (int i = 1; i < seats.size(); i++) {
            ItemDisplay seat = seats.get(i);
            if (seat != null && seat.getPassengers().isEmpty() && hasPermission(player, managed, TrustPermission.PASSENGER) && seat.addPassenger(player)) return true;
        }
        return false;
    }

    private static boolean hasPlayer(Entity entity) {
        return entity.getPassengers().stream().anyMatch(Player.class::isInstance);
    }

    public Player pilot(ManagedPlane managed) {
        ItemDisplay pilotSeat = managed.rig().seats().get(0);
        if (pilotSeat == null) return null;
        for (Entity passenger : pilotSeat.getPassengers()) if (passenger instanceof Player player) return player;
        return null;
    }

    public boolean allSeatsEmpty(ManagedPlane managed) {
        if (hasPlayer(managed.rig().root())) return false;
        return managed.rig().seats().values().stream().allMatch(seat -> seat.getPassengers().isEmpty());
    }

    public void onDismount(Player player, ManagedPlane managed) {
        plugin.navigation().off(managed);
        pilots.remove(player.getUniqueId());
        if (managed.plane().onGround()) stopEngine(managed);
        cancelDisassembly(managed, false);
    }

    public boolean startEngine(ManagedPlane managed, Player player) {
        PlaneInstance plane = managed.plane();
        if (player != null && !hasPermission(player, managed, TrustPermission.CO_PILOT)) { plugin.messages().send(player, "no-access"); return false; }
        if (!plane.ignitionUnlocked() || plane.hullHealth() <= 0) {
            if (player != null) { plugin.messages().send(player, "engine-damaged"); plugin.audio().sputter(managed); }
            return false;
        }
        if (plane.fuelUnits() <= 0) {
            if (player != null) { plugin.messages().send(player, "engine-no-fuel"); plugin.audio().sputter(managed); }
            return false;
        }
        boolean wasRunning = plane.engineRunning();
        plane.engineRunning(true);
        plugin.dock().stop(managed);
        plane.noPilotTicks(0);
        if (!wasRunning) plugin.audio().start(managed);
        physics.ensureActive(managed);
        if (player != null) { plugin.messages().send(player, "engine-on"); audit(managed, player.getName(), "ENGINE_ON"); }
        return true;
    }

    public void stopEngine(ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        boolean wasRunning = plane.engineRunning();
        plane.engineRunning(false);
        plane.targetThrottle(0);
        plane.throttle(0);
        plane.speedBps(0);
        plane.autopilotHeading(false);
        plane.autopilotAltitude(false);
        if (wasRunning) plugin.audio().stop(managed);
        if (plane.onGround() && !towSessions.containsKey(plane.planeUuid())) plane.stopTask();
        if (!shuttingDown) plugin.dock().wake(managed);
    }

    public void ensureActive(ManagedPlane managed) { physics.ensureActive(managed); }
    public FlightPhysicsEngine physics() { return physics; }

    public int planeLimit(Player player) {
        if (!plugin.config().fleetLimitEnabled() || player.hasPermission("praxios.planes.admin") || player.hasPermission("praxios.planes.limit.unlimited")) return -1;
        int highest = plugin.config().defaultPlaneLimit();
        for (var group : plugin.config().fleetGroups().entrySet()) {
            if (player.hasPermission("praxios.planes.group." + group.getKey())) highest = Math.max(highest, group.getValue());
        }
        for (var permission : player.getEffectivePermissions()) {
            String node = permission.getPermission();
            if (!permission.getValue() || !node.startsWith("praxios.planes.limit.")) continue;
            try { highest = Math.max(highest, Integer.parseInt(node.substring("praxios.planes.limit.".length()))); }
            catch (NumberFormatException ignored) { }
        }
        return highest;
    }

    public ControlProfile controlProfile(Player player) { return controlProfiles.getOrDefault(player.getUniqueId(), ControlProfile.COMFORT); }
    public void controlProfile(Player player, ControlProfile profile) { controlProfiles.put(player.getUniqueId(), profile); plugin.repository().saveControlProfile(player.getUniqueId(), profile); }
    public void loadControlProfile(Player player) {
        plugin.repository().loadControlProfile(player.getUniqueId()).thenAccept(profile -> plugin.scheduler().runGlobal(() -> controlProfiles.put(player.getUniqueId(), profile)));
    }

    public String currentPlaneName(UUID player) {
        UUID plane = pilots.get(player);
        ManagedPlane managed = plane == null ? null : planes.get(plane);
        return managed == null ? "" : managed.plane().customName();
    }

    public ManagedPlane targeted(Player player, double range) {
        UUID piloted = pilots.get(player.getUniqueId());
        ManagedPlane current = piloted == null ? null : planes.get(piloted);
        if (current != null) return current;
        Entity target = player.getTargetEntity((int) Math.ceil(range), false);
        if (target != null) {
            ManagedPlane managed = byEntity(target.getUniqueId());
            if (managed != null && inRange(player, managed, range)) return managed;
        }
        return null;
    }

    public void updateVisual(ManagedPlane managed) {
        plugin.pdcSerializer().writeRoot(managed.plane(), managed.rig().root());
        managed.rig().apply(managed.plane());
    }

    public void audit(ManagedPlane managed, String actor, String action) { plugin.repository().audit(managed.plane().planeUuid(), actor, action); }

    public void loadTrust(ManagedPlane managed) {
        plugin.repository().loadTrust(managed.plane().planeUuid()).thenAccept(entries -> plugin.scheduler().runGlobal(() -> {
            managed.trust().clear();
            for (TrustEntry entry : entries) managed.trust().put(entry.trustedUuid(), entry);
        }));
    }

    public void saveTrust(ManagedPlane managed, TrustEntry entry) {
        managed.trust().put(entry.trustedUuid(), entry);
        plugin.repository().saveTrust(managed.plane().planeUuid(), entry);
    }

    public void removeTrust(ManagedPlane managed, UUID player) {
        managed.trust().remove(player);
        plugin.repository().removeTrust(managed.plane().planeUuid(), player);
    }

    public boolean startDisassembly(Player player, ManagedPlane managed, boolean admin) {
        PlaneInstance plane = managed.plane();
        if (plane.disassembling() || disassemblies.containsKey(plane.planeUuid())) return false;
        if (!admin && !isOwner(player, managed) || admin && !isAdmin(player)) { plugin.messages().send(player, "not-owner"); return false; }
        if (plane.engineRunning()) { plugin.messages().send(player, "engine-must-stop"); return false; }
        if (!allSeatsEmpty(managed)) { plugin.messages().send(player, "seats-not-empty"); return false; }
        if (!cargoEmpty(managed)) { plugin.messages().send(player, "cargo-not-empty"); return false; }
        plane.disassembling(true);
        plugin.dock().stop(managed);
        closeCargoViewers(managed);
        Disassembly session = new Disassembly(player.getUniqueId(), player.getLocation(), plane.hullHealth(), plugin.config().disassemblySeconds());
        disassemblies.put(plane.planeUuid(), session);
        session.task = plugin.scheduler().repeatEntity(plane.root(), () -> tickDisassembly(managed), 20, () -> cancelDisassembly(managed, false));
        plugin.messages().send(player, "disassembly-started");
        return true;
    }

    private void tickDisassembly(ManagedPlane managed) {
        Disassembly session = disassemblies.get(managed.plane().planeUuid());
        if (session == null) return;
        Player player = Bukkit.getPlayer(session.actor);
        Location current = player == null ? null : player.getLocation();
        if (player == null || !player.isOnline() || current.getWorld() != session.origin.getWorld()
                || current.distanceSquared(session.origin) > 4 || managed.plane().hullHealth() != session.hull
                || !allSeatsEmpty(managed) || !cargoEmpty(managed)) {
            cancelDisassembly(managed, true); return;
        }
        plugin.messages().actionbar(player, plugin.messages().component("disassembly-progress", Map.of("seconds", Integer.toString(session.remaining))));
        if (session.remaining-- > 1) return;
        disassemblies.remove(managed.plane().planeUuid());
        if (session.task != null) session.task.cancel();
        completePacking(player, managed);
    }

    private void completePacking(Player player, ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        double originalFuel = plane.fuelUnits();
        int coalBack = (int) Math.floor(originalFuel / 200.0);
        plane.fuelUnits(originalFuel - coalBack * 200.0);
        ItemStack packed = plugin.items().createPackedPlane(plane);
        plugin.repository().savePlane(plane, true).thenAccept(ignored -> plugin.scheduler().runEntity(plane.root(), () -> {
            if (!plane.root().isValid()) {
                plane.fuelUnits(originalFuel);
                plane.disassembling(false);
                plugin.repository().setPackedStatus(plane.planeUuid(), false);
                return;
            }
            if (player.isOnline()) {
                plugin.items().give(player, packed);
                for (int left = coalBack; left > 0; left -= 64) plugin.items().give(player, ItemStack.of(Material.COAL, Math.min(64, left)));
            } else {
                plane.root().getWorld().dropItemNaturally(plane.root().getLocation(), packed);
                for (int left = coalBack; left > 0; left -= 64) plane.root().getWorld().dropItemNaturally(plane.root().getLocation(), ItemStack.of(Material.COAL, Math.min(64, left)));
            }
            audit(managed, player.getName(), "PACKED");
            managed.rig().remove();
            unregister(managed);
            if (player.isOnline()) plugin.messages().send(player, "packed");
        }, () -> { })).exceptionally(error -> {
            plane.fuelUnits(originalFuel);
            plane.disassembling(false);
            if (plane.root() != null && plane.root().isValid()) plugin.pdcSerializer().writeRoot(plane, plane.root());
            plugin.getLogger().severe("Packing aborted because SQLite failed for " + plane.planeUuid() + ": " + error.getMessage());
            return null;
        });
    }

    public void cancelDisassembly(ManagedPlane managed, boolean notify) {
        Disassembly session = disassemblies.remove(managed.plane().planeUuid());
        managed.plane().disassembling(false);
        if (session == null) return;
        if (session.task != null) session.task.cancel();
        if (notify) {
            Player player = Bukkit.getPlayer(session.actor);
            if (player != null) plugin.messages().send(player, "disassembly-cancelled");
        }
    }

    public void cancelDisassembly(Player player) {
        for (ManagedPlane managed : planes.values()) {
            Disassembly session = disassemblies.get(managed.plane().planeUuid());
            if (session != null && session.actor.equals(player.getUniqueId())) cancelDisassembly(managed, true);
        }
    }

    public boolean repair(Player player, ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        if (!hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) { plugin.messages().send(player, "no-access"); return false; }
        if (plane.engineRunning()) { plugin.messages().send(player, "engine-must-stop"); return false; }
        if (plane.hullHealth() >= plane.maxHullHealth()) { plugin.messages().send(player, "repair-full"); return false; }
        boolean broken = plane.hullHealth() <= 0;
        if (broken && !plane.onGround()) { plugin.messages().send(player, "repair-materials", Map.of("materials", "grounded landing required")); return false; }
        int iron = broken ? plane.planeClass() == PlaneClass.CARGO_TWIN ? 4 : 2 : 1;
        boolean hasIron = plugin.items().countPureVanilla(player.getInventory(), material -> material == Material.IRON_INGOT) >= iron;
        boolean hasWood = broken || plugin.items().countPureVanilla(player.getInventory(), material -> material == plane.woodStyle().planks()) >= 1;
        boolean hasPropeller = !broken || hasPart(player.getInventory(), CraftPartType.PROPELLER);
        if (!hasIron || !hasWood || !hasPropeller) {
            String requirement = broken ? "1 Propeller + " + iron + " Iron Ingots" : "1 " + plane.woodStyle() + " Planks + 1 Iron Ingot";
            plugin.messages().send(player, "repair-materials", Map.of("materials", requirement)); return false;
        }
        if (!broken) plugin.items().consumePureVanilla(player.getInventory(), material -> material == plane.woodStyle().planks(), 1);
        else plugin.items().consumePart(player.getInventory(), CraftPartType.PROPELLER, 1);
        plugin.items().consumePureVanilla(player.getInventory(), material -> material == Material.IRON_INGOT, iron);
        if (broken) { plane.maxHullHealth(plugin.config().settings(plane.planeClass()).maxHull()); plane.hullHealth(plane.maxHullHealth() * .30); plane.ignitionUnlocked(true); }
        else plane.hullHealth(plane.hullHealth() + plane.maxHullHealth() * .25);
        updateVisual(managed); plugin.repository().savePlane(plane, false); audit(managed, player.getName(), "REPAIRED");
        plugin.messages().send(player, "repaired", Map.of("hull", Double.toString(plane.hullHealth()), "max", Double.toString(plane.maxHullHealth())));
        return true;
    }

    private boolean hasPart(Inventory inventory, CraftPartType type) {
        for (ItemStack item : inventory.getContents()) if (plugin.items().partType(item) == type) return true;
        return false;
    }

    public boolean changeWood(Player player, ManagedPlane managed, WoodStyle style) {
        if (!hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return false;
        if (plugin.items().countPureVanilla(player.getInventory(), material -> material == style.planks()) < 6
                || plugin.items().countPureVanilla(player.getInventory(), material -> material == Material.HONEYCOMB) < 1) {
            plugin.messages().send(player, "repair-materials", Map.of("materials", "6 " + style + " Planks + 1 Honeycomb")); return false;
        }
        plugin.items().consumePureVanilla(player.getInventory(), material -> material == style.planks(), 6);
        plugin.items().consumePureVanilla(player.getInventory(), material -> material == Material.HONEYCOMB, 1);
        managed.plane().woodStyle(style); updateVisual(managed); plugin.repository().savePlane(managed.plane(), false);
        player.playSound(player.getLocation(), Sound.ITEM_HONEYCOMB_WAX_ON, 1, 1);
        plugin.messages().send(player, "wood-changed", Map.of("style", style.name())); return true;
    }

    public boolean changeDye(Player player, ManagedPlane managed, DyeColor color) {
        if (!hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return false;
        Material dye = Material.valueOf(color.name() + "_DYE");
        if (!plugin.items().consumePureVanilla(player.getInventory(), material -> material == dye, 4)) {
            plugin.messages().send(player, "repair-materials", Map.of("materials", "4 " + color + " Dye")); return false;
        }
        managed.plane().wingDye(color); updateVisual(managed); plugin.repository().savePlane(managed.plane(), false);
        player.playSound(player.getLocation(), Sound.ITEM_DYE_USE, 1, 1);
        plugin.messages().send(player, "dye-changed", Map.of("color", color.name())); return true;
    }

    public boolean installModule(Player player, ManagedPlane managed, UpgradeModule module) {
        PlaneInstance plane = managed.plane();
        if (!hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return false;
        if (plane.engineRunning()) { plugin.messages().send(player, "engine-must-stop"); return false; }
        if (plane.hasModule(module)) { plugin.messages().send(player, "module-duplicate"); return false; }
        if (plane.modules().size() >= 3) { plugin.messages().send(player, "module-full"); return false; }
        if (!plugin.items().consumeMatching(player.getInventory(), item -> plugin.items().moduleType(item) == module, 1)) { plugin.messages().send(player, "module-missing"); return false; }
        plane.addModule(module);
        applyModuleCapacity(plane);
        updateVisual(managed); plugin.repository().savePlane(plane, false); audit(managed, player.getName(), "MODULE_ADD_" + module);
        plugin.messages().send(player, "module-installed", Map.of("module", module.englishName())); return true;
    }

    public boolean removeModule(Player player, ManagedPlane managed, UpgradeModule module) {
        PlaneInstance plane = managed.plane();
        if (!hasPermission(player, managed, TrustPermission.REFUEL_REPAIR) || plane.engineRunning()) return false;
        if (!plane.hasModule(module)) return false;
        double base = plugin.config().settings(plane.planeClass()).maxFuel();
        int coalBack = 0;
        if (module == UpgradeModule.EXTRA_FUEL_TANK) {
            double excess = Math.max(0, plane.fuelUnits() - base);
            coalBack = (int) Math.floor(excess / 200.0);
            if (plane.fuelUnits() - coalBack * 200.0 > base) { plugin.messages().send(player, "module-tank-excess"); return false; }
            plane.fuelUnits(plane.fuelUnits() - coalBack * 200.0);
        }
        plane.removeModule(module); applyModuleCapacity(plane);
        plugin.items().give(player, plugin.items().createModule(module));
        if (coalBack > 0) plugin.items().give(player, ItemStack.of(Material.COAL, coalBack));
        updateVisual(managed); plugin.repository().savePlane(plane, false); audit(managed, player.getName(), "MODULE_REMOVE_" + module);
        plugin.messages().send(player, "module-removed", Map.of("module", module.englishName())); return true;
    }

    public void applyModuleCapacity(PlaneInstance plane) {
        double base = plugin.config().settings(plane.planeClass()).maxFuel();
        plane.maxFuelUnits(base * (plane.hasModule(UpgradeModule.EXTRA_FUEL_TANK) ? 1.75 : 1.0));
    }

    public void startRefuel(Player player, ManagedPlane managed) {
        if (refuelTasks.containsKey(managed.plane().planeUuid())) return;
        if (!hasPermission(player, managed, TrustPermission.REFUEL_REPAIR) || managed.plane().engineRunning()) { plugin.messages().send(player, "engine-must-stop"); return; }
        ScheduledTaskHandle handle = plugin.scheduler().repeatEntity(managed.rig().root(), () -> {
            if (!inRange(player, managed, 6) || managed.plane().engineRunning() || !refuelFromHand(player, managed)) stopRefuel(managed);
        }, 4, () -> stopRefuel(managed));
        refuelTasks.put(managed.plane().planeUuid(), handle);
    }

    public void stopRefuel(ManagedPlane managed) {
        ScheduledTaskHandle handle = refuelTasks.remove(managed.plane().planeUuid());
        if (handle != null) handle.cancel();
    }

    private boolean refuelFromHand(Player player, ManagedPlane managed) {
        ItemStack item = player.getInventory().getItemInMainHand();
        int value = plugin.items().fuelValue(item, plugin.hooks().cannabis());
        if (value <= 0) return false;
        if (!acceptsFuel(managed.plane(), value)) { plugin.messages().send(player, "fuel-too-large"); return false; }
        managed.plane().fuelUnits(managed.plane().fuelUnits() + value);
        if (item.getAmount() <= 1) player.getInventory().setItemInMainHand(null);
        else { item = item.clone(); item.setAmount(item.getAmount() - 1); player.getInventory().setItemInMainHand(item); }
        updateVisual(managed); plugin.repository().savePlane(managed.plane(), false);
        plugin.messages().actionbar(player, Component.text("⛽ " + Math.round(managed.plane().fuelUnits()) + " / " + Math.round(managed.plane().maxFuelUnits()), NamedTextColor.YELLOW));
        return true;
    }

    public boolean refuelOnce(Player player, ManagedPlane managed, Inventory source) {
        PlaneInstance plane = managed.plane();
        if (plane.engineRunning() || !hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return false;
        List<Map.Entry<Material, Integer>> fuels = plugin.config().fuels().entrySet().stream().sorted(Map.Entry.comparingByValue()).toList();
        for (var entry : fuels) {
            int value = entry.getValue();
            if (!acceptsFuel(plane, value)) continue;
            if (plugin.items().consumePureVanilla(source, material -> material == entry.getKey(), 1)) {
                plane.fuelUnits(plane.fuelUnits() + value); updateVisual(managed); plugin.repository().savePlane(plane, false);
                plugin.messages().send(player, "refueled", Map.of("amount", Integer.toString(value))); return true;
            }
        }
        plugin.messages().send(player, "not-fuel"); return false;
    }

    public boolean refuelCursor(Player player, ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        ItemStack cursor = player.getOpenInventory().getCursor();
        int value = plugin.items().fuelValue(cursor, plugin.hooks().cannabis());
        if (plane.engineRunning() || !hasPermission(player, managed, TrustPermission.REFUEL_REPAIR)) return false;
        if (value <= 0) { plugin.messages().send(player, "not-fuel"); return false; }
        if (!acceptsFuel(plane, value)) { plugin.messages().send(player, "fuel-too-large"); return false; }
        plane.fuelUnits(plane.fuelUnits() + value);
        ItemStack remaining = cursor.clone();
        remaining.setAmount(cursor.getAmount() - 1);
        player.getOpenInventory().setCursor(remaining.getAmount() == 0 ? null : remaining);
        updateVisual(managed);
        plugin.repository().savePlane(plane, false);
        plugin.messages().send(player, "refueled", Map.of("amount", Integer.toString(value)));
        return true;
    }

    public boolean autoRefuel(ManagedPlane managed) {
        PlaneInstance plane = managed.plane();
        if (!plane.autoRefuel() || plane.disassembling() || plane.cargoLocked() || plane.fuelUnits() >= plane.maxFuelUnits() * .10) return false;
        List<Map.Entry<Material, Integer>> fuels = plugin.config().fuels().entrySet().stream().sorted(Map.Entry.comparingByValue()).toList();
        for (var entry : fuels) {
            if (!acceptsFuel(plane, entry.getValue())) continue;
            if (plugin.items().consumePureVanilla(managed.cargo(), material -> material == entry.getKey(), 1)) {
                plane.fuelUnits(plane.fuelUnits() + entry.getValue()); saveCargo(managed); return true;
            }
        }
        return false;
    }

    private static boolean acceptsFuel(PlaneInstance plane, int value) {
        double free = plane.maxFuelUnits() - plane.fuelUnits();
        return free > 0 && (value < 500 || free >= value * .5);
    }

    public boolean startTow(Player player, ManagedPlane managed) {
        if (towSessions.containsKey(managed.plane().planeUuid())) { stopTow(managed); return true; }
        if (managed.plane().engineRunning() || !allSeatsEmpty(managed) || !plugin.items().isPureVanillaIngredient(player.getInventory().getItemInMainHand())
                || player.getInventory().getItemInMainHand().getType() != Material.LEAD) return false;
        PlaneTowSession session = new PlaneTowSession(plugin, this, managed, player);
        towSessions.put(managed.plane().planeUuid(), session);
        session.start();
        return true;
    }

    public void stopTow(ManagedPlane managed) {
        PlaneTowSession session = towSessions.remove(managed.plane().planeUuid());
        if (session != null) session.stop();
        if (managed.plane().onGround() && !managed.plane().engineRunning()) managed.plane().stopTask();
        plugin.dock().wake(managed);
    }

    public PlaneTowSession tow(ManagedPlane managed) { return towSessions.get(managed.plane().planeUuid()); }
    public Map<UUID, PlaneTowSession> towSessions() { return towSessions; }
}
