package de.praxios.planes.hook;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public final class ClaimProtectionHook {
    public record Decision(boolean allowed, String failMessageKey) { }
    private static final Decision ALLOWED = new Decision(true, "");

    private final Plugin plugin;
    private final Plugin blocklords;
    private final AtomicInteger warnings = new AtomicInteger();
    private Object villages;
    private Method at;
    private Method legacyAt;
    private Method personalAt;
    private Method role;
    private Method activeZone;
    private volatile boolean broken;

    public ClaimProtectionHook(Plugin plugin) {
        this.plugin = plugin;
        blocklords = plugin.getServer().getPluginManager().getPlugin("BlockLords");
        if (blocklords != null) initialize();
    }

    private void initialize() {
        try {
            Method villagesGetter = blocklords.getClass().getMethod("villages");
            villages = villagesGetter.invoke(blocklords);
            if (villages == null) throw new IllegalStateException("BlockLords villages() returned null");
            Class<?> service = villagesGetter.getReturnType();
            at = service.getMethod("at", Location.class);
            legacyAt = service.getMethod("legacyAt", Location.class);
            personalAt = service.getMethod("personalAt", Location.class);
            role = service.getMethod("role", long.class, UUID.class);
            Class<?> guard = Class.forName("eu.praxios.blocklords.game.GameSessionGuard", false, blocklords.getClass().getClassLoader());
            activeZone = guard.getMethod("isActiveZone", Location.class);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            broken = true;
            warn("required public signature is unavailable", exception);
        }
    }

    public Decision canPlace(Player player, Location location) {
        if (blocklords == null) return ALLOWED;
        if (broken) return new Decision(false, "placement-claim");
        try {
            if ((boolean) activeZone.invoke(null, location)) return new Decision(false, "placement-game-zone");
            return canBuild(player, location);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            fail(exception);
            return new Decision(false, "placement-claim");
        }
    }

    public Decision canInteract(Player player, Location location) {
        if (blocklords == null) return ALLOWED;
        if (broken) return new Decision(false, "placement-claim");
        try { return canBuild(player, location); }
        catch (ReflectiveOperationException | RuntimeException exception) {
            fail(exception);
            return new Decision(false, "placement-claim");
        }
    }

    private Decision canBuild(Player player, Location location) throws ReflectiveOperationException {
        Object legacy = optional(legacyAt.invoke(villages, location));
        if (legacy != null) {
            Object owner = legacy.getClass().getMethod("owner").invoke(legacy);
            return player.getUniqueId().equals(owner) ? ALLOWED : new Decision(false, "placement-claim");
        }
        Object personal = optional(personalAt.invoke(villages, location));
        if (personal != null) {
            Object owner = personal.getClass().getMethod("owner").invoke(personal);
            String status = String.valueOf(personal.getClass().getMethod("status").invoke(personal));
            long villageId = (long) personal.getClass().getMethod("villageId").invoke(personal);
            Object membership = role.invoke(villages, villageId, player.getUniqueId());
            return player.getUniqueId().equals(owner) && "ASSIGNED".equals(status) && membership != null
                    ? ALLOWED : new Decision(false, "placement-claim");
        }
        Object village = optional(at.invoke(villages, location));
        if (village == null) return ALLOWED;
        long villageId = (long) village.getClass().getMethod("id").invoke(village);
        Object value = role.invoke(villages, villageId, player.getUniqueId());
        return supportedRole(value) ? ALLOWED : new Decision(false, "placement-claim");
    }

    public boolean canClanAccess(Player player, Location location) {
        if (blocklords == null || broken) return false;
        try {
            Object village = optional(at.invoke(villages, location));
            if (village == null) return false;
            long villageId = (long) village.getClass().getMethod("id").invoke(village);
            return supportedRole(role.invoke(villages, villageId, player.getUniqueId()));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            fail(exception);
            return false;
        }
    }

    private static boolean supportedRole(Object value) {
        String name = String.valueOf(value);
        return "LANDHERR".equals(name) || "GEFOLGSMANN".equals(name) || "BUERGER".equals(name);
    }

    private static Object optional(Object value) {
        return value instanceof Optional<?> optional ? optional.orElse(null) : null;
    }

    private void fail(Throwable exception) {
        broken = true;
        warn("contract changed; new placements and clan access are denied", exception);
    }

    private void warn(String message, Throwable exception) {
        int count = warnings.incrementAndGet();
        if (count == 1) plugin.getLogger().log(java.util.logging.Level.WARNING, "BlockLords protection hook: " + message + " (" + exception + ")", exception);
        else if (count <= 3) plugin.getLogger().warning("BlockLords protection hook: " + message + " (" + exception + ")");
    }

    public boolean available() { return blocklords != null && !broken; }
}
