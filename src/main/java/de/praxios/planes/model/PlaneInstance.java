package de.praxios.planes.model;

import de.praxios.planes.core.scheduler.ScheduledTaskHandle;
import de.praxios.planes.core.trust.AccessMode;
import org.bukkit.DyeColor;
import org.bukkit.entity.ItemDisplay;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class PlaneInstance {
    private final UUID planeUuid;
    private UUID rootEntityUuid;
    private PlaneClass planeClass;
    private UUID ownerUuid;
    private String ownerName;
    private String customName;
    private NametagMode nametagMode = NametagMode.HOVER_ONLY;
    private AccessMode accessMode = AccessMode.PRIVATE;
    private WoodStyle woodStyle = WoodStyle.SPRUCE;
    private DyeColor wingDye = DyeColor.WHITE;
    private double hullHealth;
    private double maxHullHealth;
    private double fuelUnits;
    private double maxFuelUnits;
    private boolean autoRefuel;
    private boolean ignitionUnlocked = true;
    private boolean headlightOn;
    private final Set<UpgradeModule> modules = EnumSet.noneOf(UpgradeModule.class);
    private byte[] cargoBytes = new byte[0];
    private boolean cargoLocked;
    private String cargoError = "";

    private transient ItemDisplay root;
    private transient ScheduledTaskHandle activeTask;
    private transient boolean engineRunning;
    private transient boolean onGround = true;
    private transient double speedBps;
    private transient double throttle;
    private transient double targetThrottle;
    private transient float yaw;
    private transient float pitch;
    private transient float roll;
    private transient float propellerAngle;
    private transient int reverseTicks;
    private transient int noPilotTicks;
    private transient int activeTicks;
    private transient boolean autopilotHeading;
    private transient boolean autopilotAltitude;
    private transient double autopilotY;
    private transient float autopilotYaw;
    private transient boolean teleportPending;
    private transient boolean disassembling;
    private transient long lastChunkRequest;
    private transient Double waterSurfaceY;
    private transient boolean unmannedDescent;

    public PlaneInstance(UUID planeUuid, UUID rootEntityUuid, PlaneClass planeClass, UUID ownerUuid, String ownerName,
                         String customName, double hullHealth, double maxHullHealth, double maxFuelUnits) {
        this.planeUuid = planeUuid;
        this.rootEntityUuid = rootEntityUuid;
        this.planeClass = planeClass;
        this.ownerUuid = ownerUuid;
        this.ownerName = ownerName;
        this.customName = customName;
        this.hullHealth = hullHealth;
        this.maxHullHealth = maxHullHealth;
        this.maxFuelUnits = maxFuelUnits;
    }

    public UUID planeUuid() { return planeUuid; }
    public UUID rootEntityUuid() { return rootEntityUuid; }
    public void rootEntityUuid(UUID value) { rootEntityUuid = value; }
    public PlaneClass planeClass() { return planeClass; }
    public void planeClass(PlaneClass value) { planeClass = value; }
    public UUID ownerUuid() { return ownerUuid; }
    public void ownerUuid(UUID value) { ownerUuid = value; }
    public String ownerName() { return ownerName; }
    public void ownerName(String value) { ownerName = value; }
    public String customName() { return customName; }
    public void customName(String value) { customName = value; }
    public NametagMode nametagMode() { return nametagMode; }
    public void nametagMode(NametagMode value) { nametagMode = value; }
    public AccessMode accessMode() { return accessMode; }
    public void accessMode(AccessMode value) { accessMode = value; }
    public WoodStyle woodStyle() { return woodStyle; }
    public void woodStyle(WoodStyle value) { woodStyle = value; }
    public DyeColor wingDye() { return wingDye; }
    public void wingDye(DyeColor value) { wingDye = value; }
    public double hullHealth() { return hullHealth; }
    public void hullHealth(double value) { hullHealth = Math.clamp(value, 0.0, maxHullHealth); }
    public double maxHullHealth() { return maxHullHealth; }
    public void maxHullHealth(double value) { maxHullHealth = Math.max(1, value); hullHealth = Math.min(hullHealth, maxHullHealth); }
    public double fuelUnits() { return fuelUnits; }
    public void fuelUnits(double value) { fuelUnits = Math.clamp(value, 0.0, maxFuelUnits); }
    public double maxFuelUnits() { return maxFuelUnits; }
    public void maxFuelUnits(double value) { maxFuelUnits = Math.max(1, value); fuelUnits = Math.min(fuelUnits, maxFuelUnits); }
    public boolean autoRefuel() { return autoRefuel; }
    public void autoRefuel(boolean value) { autoRefuel = value; }
    public boolean ignitionUnlocked() { return ignitionUnlocked; }
    public void ignitionUnlocked(boolean value) { ignitionUnlocked = value; }
    public boolean headlightOn() { return headlightOn; }
    public void headlightOn(boolean value) { headlightOn = value; }
    public Set<UpgradeModule> modules() { return new LinkedHashSet<>(modules); }
    public void modules(Set<UpgradeModule> values) { modules.clear(); modules.addAll(values); }
    public boolean hasModule(UpgradeModule module) { return modules.contains(module); }
    public boolean addModule(UpgradeModule module) { return modules.size() < 3 && modules.add(module); }
    public boolean removeModule(UpgradeModule module) { return modules.remove(module); }
    public byte[] cargoBytes() { return Arrays.copyOf(cargoBytes, cargoBytes.length); }
    public void cargoBytes(byte[] value) { cargoBytes = value == null ? new byte[0] : Arrays.copyOf(value, value.length); }
    public boolean cargoLocked() { return cargoLocked; }
    public String cargoError() { return cargoError; }
    public void cargoLock(String error) { cargoLocked = true; cargoError = error; }
    public void cargoUnlock() { cargoLocked = false; cargoError = ""; }
    public ItemDisplay root() { return root; }
    public void root(ItemDisplay value) { root = value; rootEntityUuid = value == null ? rootEntityUuid : value.getUniqueId(); }
    public ScheduledTaskHandle activeTask() { return activeTask; }
    public void activeTask(ScheduledTaskHandle value) { activeTask = value; }
    public boolean engineRunning() { return engineRunning; }
    public void engineRunning(boolean value) { engineRunning = value; }
    public boolean onGround() { return onGround; }
    public void onGround(boolean value) { onGround = value; }
    public double speedBps() { return speedBps; }
    public void speedBps(double value) { speedBps = value; }
    public double throttle() { return throttle; }
    public void throttle(double value) { throttle = Math.clamp(value, 0.0, 1.0); }
    public double targetThrottle() { return targetThrottle; }
    public void targetThrottle(double value) { targetThrottle = Math.clamp(value, 0.0, 1.0); }
    public float yaw() { return yaw; }
    public void yaw(float value) { yaw = value; }
    public float pitch() { return pitch; }
    public void pitch(float value) { pitch = value; }
    public float roll() { return roll; }
    public void roll(float value) { roll = value; }
    public float propellerAngle() { return propellerAngle; }
    public void propellerAngle(float value) { propellerAngle = value; }
    public int reverseTicks() { return reverseTicks; }
    public void reverseTicks(int value) { reverseTicks = value; }
    public int noPilotTicks() { return noPilotTicks; }
    public void noPilotTicks(int value) { noPilotTicks = value; }
    public int activeTicks() { return activeTicks; }
    public void activeTicks(int value) { activeTicks = value; }
    public boolean autopilotHeading() { return autopilotHeading; }
    public void autopilotHeading(boolean value) { autopilotHeading = value; }
    public boolean autopilotAltitude() { return autopilotAltitude; }
    public void autopilotAltitude(boolean value) { autopilotAltitude = value; }
    public double autopilotY() { return autopilotY; }
    public void autopilotY(double value) { autopilotY = value; }
    public float autopilotYaw() { return autopilotYaw; }
    public void autopilotYaw(float value) { autopilotYaw = value; }
    public boolean teleportPending() { return teleportPending; }
    public void teleportPending(boolean value) { teleportPending = value; }
    public boolean disassembling() { return disassembling; }
    public void disassembling(boolean value) { disassembling = value; }
    public long lastChunkRequest() { return lastChunkRequest; }
    public void lastChunkRequest(long value) { lastChunkRequest = value; }
    public Double waterSurfaceY() { return waterSurfaceY; }
    public void waterSurfaceY(Double value) { waterSurfaceY = value; }
    public boolean unmannedDescent() { return unmannedDescent; }
    public void unmannedDescent(boolean value) { unmannedDescent = value; }

    public void resetFlightState() {
        stopTask();
        engineRunning = false;
        speedBps = 0;
        throttle = 0;
        targetThrottle = 0;
        roll = 0;
        pitch = 0;
        reverseTicks = 0;
        noPilotTicks = 0;
        activeTicks = 0;
        autopilotHeading = false;
        autopilotAltitude = false;
        teleportPending = false;
        disassembling = false;
    }

    public void stopTask() {
        if (activeTask != null) activeTask.cancel();
        activeTask = null;
    }
}
