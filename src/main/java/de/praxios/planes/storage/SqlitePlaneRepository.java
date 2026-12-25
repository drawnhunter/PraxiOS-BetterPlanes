package de.praxios.planes.storage;

import de.praxios.planes.core.config.ConfigManager;
import de.praxios.planes.core.scheduler.FoliaScheduler;
import de.praxios.planes.core.trust.TrustEntry;
import de.praxios.planes.core.trust.TrustPermission;
import de.praxios.planes.model.AirfieldBeacon;
import de.praxios.planes.model.AudioMode;
import de.praxios.planes.model.BeaconCategory;
import de.praxios.planes.model.BeaconVisibility;
import de.praxios.planes.model.ControlProfile;
import de.praxios.planes.model.PlaneAuditEntry;
import de.praxios.planes.model.PlaneInstance;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

public final class SqlitePlaneRepository {
    public record PlaneIndex(String planeUuid, String rootEntityUuid, String ownerUuid, String ownerName,
                             String planeClass, String customName, String worldName, double x, double y, double z,
                             double hull, double maxHull, double fuel, double maxFuel, String wood, String dye,
                             String access, String modules, boolean packed, long updatedAt) {
        public static PlaneIndex snapshot(PlaneInstance plane, boolean packed) {
            var root = plane.root();
            if (root == null) throw new IllegalStateException("Plane root is not loaded");
            var location = root.getLocation();
            return new PlaneIndex(plane.planeUuid().toString(), root.getUniqueId().toString(), plane.ownerUuid().toString(),
                    plane.ownerName(), plane.planeClass().name(), plane.customName(), location.getWorld().getName(),
                    location.getX(), location.getY(), location.getZ(), plane.hullHealth(), plane.maxHullHealth(),
                    plane.fuelUnits(), plane.maxFuelUnits(), plane.woodStyle().name(), plane.wingDye().name(),
                    plane.accessMode().name(), PlanePdcSerializer.modulesString(plane.modules()), packed, System.currentTimeMillis());
        }
    }

    @FunctionalInterface private interface SqlWork<T> { T run(Connection connection) throws Exception; }
    private record Work<T>(SqlWork<T> action, CompletableFuture<T> future) { }

    private final FoliaScheduler scheduler;
    private final Logger logger;
    private final File file;
    private final ConcurrentLinkedQueue<Work<?>> queue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean draining = new AtomicBoolean();
    private final AtomicInteger repeatedErrors = new AtomicInteger();
    private final Map<UUID, Integer> countCache = new ConcurrentHashMap<>();
    private volatile Connection connection;
    private volatile boolean ready;
    private volatile boolean closing;

    public SqlitePlaneRepository(FoliaScheduler scheduler, File file, Logger logger) {
        this.scheduler = scheduler;
        this.file = file;
        this.logger = logger;
    }

    public CompletableFuture<Boolean> initialize() {
        return submit(connection -> {
            Class.forName("org.sqlite.JDBC");
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
                statement.execute("PRAGMA busy_timeout = 5000");
                statement.execute("PRAGMA journal_mode = WAL");
                statement.execute("PRAGMA synchronous = NORMAL");
                createSchema(connection);
                try (ResultSet result = statement.executeQuery("SELECT 1")) {
                    if (!result.next() || result.getInt(1) != 1) throw new SQLException("SELECT 1 returned no valid result");
                }
            }
            ready = true;
            return true;
        });
    }

    private Connection open() throws SQLException {
        Connection current = connection;
        if (current == null || current.isClosed()) {
            File parent = file.getParentFile();
            if (!parent.exists() && !parent.mkdirs()) throw new SQLException("Cannot create plugin data directory");
            current = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
            connection = current;
        }
        return current;
    }

    private static void createSchema(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS praxios_planes (" +
                    "plane_uuid TEXT PRIMARY KEY, root_entity_uuid TEXT, owner_uuid TEXT NOT NULL, owner_name TEXT NOT NULL," +
                    "plane_class TEXT NOT NULL, custom_name TEXT NOT NULL, world_name TEXT NOT NULL," +
                    "last_x REAL NOT NULL, last_y REAL NOT NULL, last_z REAL NOT NULL, hull_health REAL NOT NULL," +
                    "max_hull_health REAL NOT NULL, fuel_units REAL NOT NULL, max_fuel_units REAL NOT NULL," +
                    "wood_style TEXT NOT NULL, wing_dye TEXT NOT NULL, access_mode TEXT NOT NULL," +
                    "installed_modules TEXT NOT NULL DEFAULT '', packed_in_item INTEGER NOT NULL DEFAULT 0," +
                    "updated_at INTEGER NOT NULL)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_planes_owner ON praxios_planes(owner_uuid)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS praxios_plane_trust (" +
                    "plane_uuid TEXT NOT NULL, trusted_uuid TEXT NOT NULL, trusted_name TEXT NOT NULL, permissions TEXT NOT NULL," +
                    "PRIMARY KEY (plane_uuid, trusted_uuid), FOREIGN KEY (plane_uuid) REFERENCES praxios_planes(plane_uuid) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS praxios_plane_logs (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, plane_uuid TEXT NOT NULL, timestamp INTEGER NOT NULL," +
                    "actor_name TEXT NOT NULL, action TEXT NOT NULL, FOREIGN KEY (plane_uuid) REFERENCES praxios_planes(plane_uuid) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS praxios_airfield_beacons (" +
                    "beacon_uuid TEXT PRIMARY KEY, owner_uuid TEXT NOT NULL, owner_name TEXT NOT NULL," +
                    "beacon_name TEXT NOT NULL, category TEXT NOT NULL DEFAULT 'RUNWAY'," +
                    "visibility TEXT NOT NULL DEFAULT 'PRIVATE', world_name TEXT NOT NULL," +
                    "block_x INTEGER NOT NULL, block_y INTEGER NOT NULL, block_z INTEGER NOT NULL," +
                    "dish_yaw REAL NOT NULL DEFAULT 0.0, active INTEGER NOT NULL DEFAULT 0," +
                    "created_at INTEGER NOT NULL, UNIQUE(world_name, block_x, block_y, block_z))");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_beacons_world ON praxios_airfield_beacons(world_name)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS praxios_pilot_prefs (" +
                    "player_uuid TEXT PRIMARY KEY, control_profile TEXT NOT NULL DEFAULT 'COMFORT')");
            boolean audioMode = false;
            try (ResultSet columns = statement.executeQuery("PRAGMA table_info(praxios_pilot_prefs)")) {
                while (columns.next()) if (columns.getString("name").equals("audio_mode")) { audioMode = true; break; }
            }
            if (!audioMode) statement.executeUpdate("ALTER TABLE praxios_pilot_prefs ADD COLUMN audio_mode TEXT NOT NULL DEFAULT 'AUTO'");
            int version;
            try (ResultSet result = statement.executeQuery("PRAGMA user_version")) { result.next(); version = result.getInt(1); }
            if (version < 1) statement.executeUpdate("PRAGMA user_version = 1");
            else if (version != 1) throw new SQLException("Unsupported schema user_version " + version);
        }
    }

    public CompletableFuture<Void> savePlane(PlaneInstance plane, boolean packed) {
        PlaneIndex index = PlaneIndex.snapshot(plane, packed);
        return savePlane(index);
    }

    public CompletableFuture<Void> savePlane(PlaneIndex index) {
        return submit(connection -> {
            String sql = "INSERT INTO praxios_planes (plane_uuid,root_entity_uuid,owner_uuid,owner_name,plane_class,custom_name," +
                    "world_name,last_x,last_y,last_z,hull_health,max_hull_health,fuel_units,max_fuel_units,wood_style,wing_dye," +
                    "access_mode,installed_modules,packed_in_item,updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) " +
                    "ON CONFLICT(plane_uuid) DO UPDATE SET root_entity_uuid=excluded.root_entity_uuid,owner_uuid=excluded.owner_uuid," +
                    "owner_name=excluded.owner_name,plane_class=excluded.plane_class,custom_name=excluded.custom_name,world_name=excluded.world_name," +
                    "last_x=excluded.last_x,last_y=excluded.last_y,last_z=excluded.last_z,hull_health=excluded.hull_health," +
                    "max_hull_health=excluded.max_hull_health,fuel_units=excluded.fuel_units,max_fuel_units=excluded.max_fuel_units," +
                    "wood_style=excluded.wood_style,wing_dye=excluded.wing_dye,access_mode=excluded.access_mode," +
                    "installed_modules=excluded.installed_modules,packed_in_item=excluded.packed_in_item,updated_at=excluded.updated_at";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, index.planeUuid()); statement.setString(2, index.rootEntityUuid());
                statement.setString(3, index.ownerUuid()); statement.setString(4, index.ownerName());
                statement.setString(5, index.planeClass()); statement.setString(6, index.customName());
                statement.setString(7, index.worldName()); statement.setDouble(8, index.x());
                statement.setDouble(9, index.y()); statement.setDouble(10, index.z());
                statement.setDouble(11, index.hull()); statement.setDouble(12, index.maxHull());
                statement.setDouble(13, index.fuel()); statement.setDouble(14, index.maxFuel());
                statement.setString(15, index.wood()); statement.setString(16, index.dye());
                statement.setString(17, index.access()); statement.setString(18, index.modules());
                statement.setInt(19, index.packed() ? 1 : 0); statement.setLong(20, index.updatedAt());
                statement.executeUpdate();
            }
            countCache.remove(UUID.fromString(index.ownerUuid()));
            return null;
        });
    }

    public CompletableFuture<Integer> countPlanes(UUID owner) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM praxios_planes WHERE owner_uuid=? AND packed_in_item=0")) {
                statement.setString(1, owner.toString());
                try (ResultSet result = statement.executeQuery()) {
                    result.next();
                    int count = result.getInt(1);
                    countCache.put(owner, count);
                    return count;
                }
            }
        });
    }

    public int cachedCount(UUID owner) { return countCache.getOrDefault(owner, 0); }

    public CompletableFuture<List<PlaneIndex>> planesOf(UUID owner) {
        return submit(connection -> {
            List<PlaneIndex> result = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM praxios_planes WHERE owner_uuid=? ORDER BY custom_name,plane_uuid")) {
                statement.setString(1, owner.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) result.add(readIndex(rows));
                }
            }
            countCache.put(owner, (int) result.stream().filter(index -> !index.packed()).count());
            return result;
        });
    }

    public CompletableFuture<List<PlaneIndex>> planesSharedWith(UUID player) {
        return submit(connection -> {
            List<PlaneIndex> result = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT p.* FROM praxios_planes p JOIN praxios_plane_trust t ON t.plane_uuid=p.plane_uuid WHERE t.trusted_uuid=? AND p.owner_uuid<>? ORDER BY p.custom_name,p.plane_uuid")) {
                statement.setString(1, player.toString());
                statement.setString(2, player.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) result.add(readIndex(rows));
                }
            }
            return result;
        });
    }

    private static PlaneIndex readIndex(ResultSet row) throws SQLException {
        return new PlaneIndex(row.getString("plane_uuid"), row.getString("root_entity_uuid"), row.getString("owner_uuid"),
                row.getString("owner_name"), row.getString("plane_class"), row.getString("custom_name"), row.getString("world_name"),
                row.getDouble("last_x"), row.getDouble("last_y"), row.getDouble("last_z"), row.getDouble("hull_health"),
                row.getDouble("max_hull_health"), row.getDouble("fuel_units"), row.getDouble("max_fuel_units"),
                row.getString("wood_style"), row.getString("wing_dye"), row.getString("access_mode"),
                row.getString("installed_modules"), row.getInt("packed_in_item") != 0, row.getLong("updated_at"));
    }

    public CompletableFuture<Boolean> claimPacked(UUID plane) {
        return submit(connection -> {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement("UPDATE praxios_planes SET packed_in_item=0,updated_at=? WHERE plane_uuid=? AND packed_in_item=1")) {
                statement.setLong(1, System.currentTimeMillis());
                statement.setString(2, plane.toString());
                int changed = statement.executeUpdate();
                if (changed == 1) { connection.commit(); countCache.clear(); } else connection.rollback();
                return changed == 1;
            } catch (Exception exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        });
    }

    public CompletableFuture<Void> setPackedStatus(UUID plane, boolean packed) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("UPDATE praxios_planes SET packed_in_item=?,updated_at=? WHERE plane_uuid=?")) {
                statement.setInt(1, packed ? 1 : 0);
                statement.setLong(2, System.currentTimeMillis());
                statement.setString(3, plane.toString());
                if (statement.executeUpdate() == 1) countCache.clear();
                return null;
            }
        });
    }

    public CompletableFuture<List<TrustEntry>> loadTrust(UUID plane) {
        return submit(connection -> {
            List<TrustEntry> entries = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM praxios_plane_trust WHERE plane_uuid=? ORDER BY trusted_name")) {
                statement.setString(1, plane.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) entries.add(new TrustEntry(UUID.fromString(rows.getString("trusted_uuid")), rows.getString("trusted_name"), parsePermissions(rows.getString("permissions"))));
                }
            }
            return entries;
        });
    }

    public CompletableFuture<Void> saveTrust(UUID plane, TrustEntry entry) {
        return submit(connection -> {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement("INSERT INTO praxios_plane_trust (plane_uuid,trusted_uuid,trusted_name,permissions) VALUES (?,?,?,?) ON CONFLICT(plane_uuid,trusted_uuid) DO UPDATE SET trusted_name=excluded.trusted_name,permissions=excluded.permissions")) {
                statement.setString(1, plane.toString()); statement.setString(2, entry.trustedUuid().toString());
                statement.setString(3, entry.trustedName()); statement.setString(4, permissionString(entry.permissions()));
                statement.executeUpdate(); connection.commit(); connection.setAutoCommit(previousAutoCommit); return null;
            } catch (Exception exception) { connection.rollback(); connection.setAutoCommit(previousAutoCommit); throw exception; }
        });
    }

    public CompletableFuture<Void> removeTrust(UUID plane, UUID trusted) {
        return submit(connection -> {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement("DELETE FROM praxios_plane_trust WHERE plane_uuid=? AND trusted_uuid=?")) {
                statement.setString(1, plane.toString()); statement.setString(2, trusted.toString());
                statement.executeUpdate(); connection.commit(); connection.setAutoCommit(previousAutoCommit); return null;
            } catch (Exception exception) { connection.rollback(); connection.setAutoCommit(previousAutoCommit); throw exception; }
        });
    }

    public CompletableFuture<Boolean> transferOwnership(UUID plane, UUID newOwner, String newName, String world, double x, double y, double z) {
        return submit(connection -> {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement update = connection.prepareStatement("UPDATE praxios_planes SET owner_uuid=?,owner_name=?,world_name=?,last_x=?,last_y=?,last_z=?,updated_at=? WHERE plane_uuid=? AND packed_in_item=0");
                 PreparedStatement trust = connection.prepareStatement("DELETE FROM praxios_plane_trust WHERE plane_uuid=?")) {
                update.setString(1, newOwner.toString()); update.setString(2, newName); update.setString(3, world);
                update.setDouble(4, x); update.setDouble(5, y); update.setDouble(6, z); update.setLong(7, System.currentTimeMillis());
                update.setString(8, plane.toString());
                int updated = update.executeUpdate();
                if (updated != 1) { connection.rollback(); return false; }
                trust.setString(1, plane.toString()); trust.executeUpdate(); connection.commit();
                countCache.entrySet().removeIf(entry -> true);
                return true;
            } catch (Exception exception) { connection.rollback(); throw exception; }
            finally { connection.setAutoCommit(previousAutoCommit); }
        });
    }

    public CompletableFuture<Void> audit(UUID plane, String actor, String action) {
        String safeActor = actor.substring(0, Math.min(64, actor.length()));
        String safeAction = action.substring(0, Math.min(160, action.length()));
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("INSERT INTO praxios_plane_logs (plane_uuid,timestamp,actor_name,action) VALUES (?,?,?,?)")) {
                statement.setString(1, plane.toString()); statement.setLong(2, System.currentTimeMillis());
                statement.setString(3, safeActor); statement.setString(4, safeAction); statement.executeUpdate(); return null;
            }
        });
    }

    public CompletableFuture<List<PlaneAuditEntry>> audit(UUID plane) {
        return submit(connection -> {
            List<PlaneAuditEntry> entries = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT timestamp,actor_name,action FROM praxios_plane_logs WHERE plane_uuid=? ORDER BY id DESC LIMIT 15")) {
                statement.setString(1, plane.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) entries.add(new PlaneAuditEntry(rows.getLong(1), rows.getString(2), rows.getString(3)));
                }
            }
            return entries;
        });
    }

    public CompletableFuture<Void> saveBeacon(AirfieldBeacon beacon) {
        return submit(connection -> {
            String sql = "INSERT INTO praxios_airfield_beacons (beacon_uuid,owner_uuid,owner_name,beacon_name,category,visibility," +
                    "world_name,block_x,block_y,block_z,dish_yaw,active,created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?) " +
                    "ON CONFLICT(beacon_uuid) DO UPDATE SET owner_uuid=excluded.owner_uuid,owner_name=excluded.owner_name," +
                    "beacon_name=excluded.beacon_name,category=excluded.category,visibility=excluded.visibility,world_name=excluded.world_name," +
                    "block_x=excluded.block_x,block_y=excluded.block_y,block_z=excluded.block_z,dish_yaw=excluded.dish_yaw,active=excluded.active";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, beacon.uuid().toString()); statement.setString(2, beacon.ownerUuid().toString());
                statement.setString(3, beacon.ownerName()); statement.setString(4, beacon.name());
                statement.setString(5, beacon.category().name()); statement.setString(6, beacon.visibility().name());
                statement.setString(7, beacon.worldName()); statement.setInt(8, beacon.blockX());
                statement.setInt(9, beacon.blockY()); statement.setInt(10, beacon.blockZ());
                statement.setFloat(11, beacon.dishYaw()); statement.setInt(12, beacon.active() ? 1 : 0);
                statement.setLong(13, beacon.createdAt()); statement.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<List<AirfieldBeacon>> loadBeacons() {
        return submit(connection -> {
            List<AirfieldBeacon> result = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM praxios_airfield_beacons ORDER BY beacon_name,beacon_uuid");
                 ResultSet rows = statement.executeQuery()) {
                while (rows.next()) result.add(new AirfieldBeacon(UUID.fromString(rows.getString("beacon_uuid")),
                        UUID.fromString(rows.getString("owner_uuid")), rows.getString("owner_name"), rows.getString("beacon_name"),
                        BeaconCategory.valueOf(rows.getString("category")), BeaconVisibility.valueOf(rows.getString("visibility")),
                        rows.getString("world_name"), rows.getInt("block_x"), rows.getInt("block_y"), rows.getInt("block_z"),
                        rows.getFloat("dish_yaw"), rows.getInt("active") != 0, rows.getLong("created_at")));
            }
            return result;
        });
    }

    public CompletableFuture<Integer> countPublicBeacons(UUID owner) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM praxios_airfield_beacons WHERE owner_uuid=? AND visibility='PUBLIC'")) {
                statement.setString(1, owner.toString());
                try (ResultSet result = statement.executeQuery()) { result.next(); return result.getInt(1); }
            }
        });
    }

    public CompletableFuture<Void> deleteBeacon(UUID uuid) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("DELETE FROM praxios_airfield_beacons WHERE beacon_uuid=?")) {
                statement.setString(1, uuid.toString()); statement.executeUpdate(); return null;
            }
        });
    }

    public CompletableFuture<ControlProfile> loadControlProfile(UUID player) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT control_profile FROM praxios_pilot_prefs WHERE player_uuid=?")) {
                statement.setString(1, player.toString());
                try (ResultSet result = statement.executeQuery()) {
                    return result.next() ? ControlProfile.valueOf(result.getString(1)) : ControlProfile.COMFORT;
                }
            }
        });
    }

    public CompletableFuture<Void> saveControlProfile(UUID player, ControlProfile profile) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("INSERT INTO praxios_pilot_prefs (player_uuid,control_profile) VALUES (?,?) ON CONFLICT(player_uuid) DO UPDATE SET control_profile=excluded.control_profile")) {
                statement.setString(1, player.toString()); statement.setString(2, profile.name()); statement.executeUpdate(); return null;
            }
        });
    }

    public CompletableFuture<AudioMode> loadAudioMode(UUID player) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT audio_mode FROM praxios_pilot_prefs WHERE player_uuid=?")) {
                statement.setString(1, player.toString());
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) return AudioMode.AUTO;
                    try { return AudioMode.valueOf(result.getString(1)); }
                    catch (IllegalArgumentException exception) { return AudioMode.AUTO; }
                }
            }
        });
    }

    public CompletableFuture<Void> saveAudioMode(UUID player, AudioMode mode) {
        return submit(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("INSERT INTO praxios_pilot_prefs (player_uuid,audio_mode) VALUES (?,?) ON CONFLICT(player_uuid) DO UPDATE SET audio_mode=excluded.audio_mode")) {
                statement.setString(1, player.toString()); statement.setString(2, mode.name()); statement.executeUpdate(); return null;
            }
        });
    }

    private <T> CompletableFuture<T> submit(SqlWork<T> action) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (closing && connection == null) { future.completeExceptionally(new SQLException("Repository is closed")); return future; }
        queue.add(new Work<>(action, future));
        scheduleDrain();
        return future;
    }

    private void scheduleDrain() {
        if (closing) return;
        if (draining.compareAndSet(false, true)) scheduler.runAsync(this::drain);
    }

    private void drain() {
        try {
            Work<?> work;
            while ((work = queue.poll()) != null) execute(open(), work);
        } catch (Exception exception) {
            ready = false;
            Work<?> work;
            while ((work = queue.poll()) != null) work.future().completeExceptionally(exception);
            logFailure(exception);
        } finally {
            draining.set(false);
            if (!queue.isEmpty()) scheduleDrain();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void execute(Connection connection, Work work) {
        try { work.future().complete(work.action().run(connection)); }
        catch (Throwable throwable) { work.future().completeExceptionally(throwable); logFailure(throwable); }
    }

    private void logFailure(Throwable throwable) {
        int count = repeatedErrors.incrementAndGet();
        if (count <= 5 || count % 100 == 0) logger.severe("SQLite operation failed (error " + count + "): " + throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
    }

    public boolean isReady() { return ready && !closing; }

    public void beginShutdown() {
        closing = true;
        ready = false;
    }

    public void close(long timeoutMillis) {
        beginShutdown();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (draining.get() && System.nanoTime() < deadline) {
            try { Thread.sleep(10); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); break; }
        }
        if (draining.get()) {
            logger.warning("SQLite writer did not stop before shutdown timeout; connection left open to avoid corruption");
            return;
        }
        if (connection == null) {
            Work<?> work;
            while ((work = queue.poll()) != null) work.future().completeExceptionally(new SQLException("Repository never opened"));
            return;
        }
        CompletableFuture<Void> close = submit(connection -> {
            try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery("SELECT 1")) {
                if (!result.next() || result.getInt(1) != 1) throw new SQLException("Shutdown SELECT 1 failed");
            }
            connection.close();
            this.connection = null;
            return null;
        });
        if (draining.compareAndSet(false, true)) drain();
        if (!close.isDone()) logger.warning("SQLite close operation did not complete during controlled shutdown");
    }

    private static String permissionString(EnumSet<TrustPermission> permissions) {
        return permissions.stream().map(Enum::name).reduce((a, b) -> a + "," + b).orElse("");
    }

    private static EnumSet<TrustPermission> parsePermissions(String value) {
        EnumSet<TrustPermission> permissions = EnumSet.noneOf(TrustPermission.class);
        if (value == null || value.isBlank()) return permissions;
        for (String name : value.split(",")) {
            try { permissions.add(TrustPermission.valueOf(name.toUpperCase(Locale.ROOT))); }
            catch (IllegalArgumentException ignored) { }
        }
        return permissions;
    }
}
