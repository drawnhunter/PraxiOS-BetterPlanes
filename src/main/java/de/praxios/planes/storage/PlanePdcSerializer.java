package de.praxios.planes.storage;

import de.praxios.planes.core.config.ConfigManager;
import de.praxios.planes.core.trust.AccessMode;
import de.praxios.planes.model.NametagMode;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.model.WoodStyle;
import org.bukkit.DyeColor;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class PlanePdcSerializer {
    private static final int MAGIC = 0x50504C43;
    private static final int VERSION = 1;
    private static final int MAX_SLOTS = 36;
    private static final int MAX_ITEM_BYTES = 1_048_576;
    private static final int MAX_COMPRESSED_BYTES = 2_097_152;
    private static final int MAX_DECOMPRESSED_BYTES = 8_388_608;
    private final PlanePdcKeys keys;
    private final ConfigManager config;

    public PlanePdcSerializer(PlanePdcKeys keys, ConfigManager config) {
        this.keys = keys;
        this.config = config;
    }

    public void writeRoot(PlaneInstance plane, ItemDisplay root) {
        PersistentDataContainer pdc = root.getPersistentDataContainer();
        pdc.set(keys.planeUuid, PersistentDataType.STRING, plane.planeUuid().toString());
        pdc.set(keys.entityRole, PersistentDataType.STRING, PlanePdcKeys.EntityRole.ROOT.name());
        pdc.set(keys.planeClass, PersistentDataType.STRING, plane.planeClass().name());
        pdc.set(keys.ownerUuid, PersistentDataType.STRING, plane.ownerUuid().toString());
        pdc.set(keys.ownerName, PersistentDataType.STRING, plane.ownerName());
        pdc.set(keys.customName, PersistentDataType.STRING, plane.customName());
        pdc.set(keys.nametagMode, PersistentDataType.STRING, plane.nametagMode().name());
        pdc.set(keys.accessMode, PersistentDataType.STRING, plane.accessMode().name());
        pdc.set(keys.woodStyle, PersistentDataType.STRING, plane.woodStyle().name());
        pdc.set(keys.wingDye, PersistentDataType.STRING, plane.wingDye().name());
        pdc.set(keys.hullHealth, PersistentDataType.DOUBLE, plane.hullHealth());
        pdc.set(keys.maxHullHealth, PersistentDataType.DOUBLE, plane.maxHullHealth());
        pdc.set(keys.fuelUnits, PersistentDataType.DOUBLE, plane.fuelUnits());
        pdc.set(keys.maxFuelUnits, PersistentDataType.DOUBLE, plane.maxFuelUnits());
        pdc.set(keys.autoRefuel, PersistentDataType.BYTE, (byte) (plane.autoRefuel() ? 1 : 0));
        pdc.set(keys.ignitionUnlocked, PersistentDataType.BYTE, (byte) (plane.ignitionUnlocked() ? 1 : 0));
        pdc.set(keys.headlightOn, PersistentDataType.BYTE, (byte) (plane.headlightOn() ? 1 : 0));
        pdc.set(keys.installedModules, PersistentDataType.STRING, modulesString(plane.modules()));
        if (!plane.cargoLocked()) pdc.set(keys.cargoBytes, PersistentDataType.BYTE_ARRAY, plane.cargoBytes());
        plane.root(root);
        plane.rootEntityUuid(root.getUniqueId());
    }

    public PlaneInstance readRoot(ItemDisplay root) throws DataException {
        PersistentDataContainer pdc = root.getPersistentDataContainer();
        UUID planeId = uuid(pdc, keys.planeUuid, "plane UUID");
        UUID owner = uuid(pdc, keys.ownerUuid, "owner UUID");
        PlaneClass type = enumValue(PlaneClass.class, pdc.get(keys.planeClass, PersistentDataType.STRING), "plane class");
        double maxHull = requiredDouble(pdc, keys.maxHullHealth, "maximum hull");
        double maxFuel = requiredDouble(pdc, keys.maxFuelUnits, "maximum fuel");
        if (!Double.isFinite(maxHull) || maxHull <= 0 || !Double.isFinite(maxFuel) || maxFuel <= 0) throw new DataException("invalid maximum values");
        String ownerName = pdc.getOrDefault(keys.ownerName, PersistentDataType.STRING, owner.toString());
        PlaneInstance plane = new PlaneInstance(planeId, root.getUniqueId(), type, owner, ownerName,
                pdc.getOrDefault(keys.customName, PersistentDataType.STRING, type.englishName()),
                requiredDouble(pdc, keys.hullHealth, "hull"), maxHull, maxFuel);
        plane.nametagMode(enumValue(NametagMode.class, pdc.getOrDefault(keys.nametagMode, PersistentDataType.STRING, "HOVER_ONLY"), "nametag"));
        plane.accessMode(enumValue(AccessMode.class, pdc.getOrDefault(keys.accessMode, PersistentDataType.STRING, "PRIVATE"), "access"));
        plane.woodStyle(enumValue(WoodStyle.class, pdc.getOrDefault(keys.woodStyle, PersistentDataType.STRING, "SPRUCE"), "wood"));
        plane.wingDye(enumValue(DyeColor.class, pdc.getOrDefault(keys.wingDye, PersistentDataType.STRING, "WHITE"), "wing color"));
        double hull = requiredDouble(pdc, keys.hullHealth, "hull");
        if (!Double.isFinite(hull) || hull < 0 || hull > maxHull) throw new DataException("hull outside valid range");
        plane.hullHealth(hull);
        double fuel = pdc.getOrDefault(keys.fuelUnits, PersistentDataType.DOUBLE, 0.0);
        if (!Double.isFinite(fuel) || fuel < 0 || fuel > maxFuel) throw new DataException("fuel outside valid range");
        plane.fuelUnits(fuel);
        plane.autoRefuel(pdc.getOrDefault(keys.autoRefuel, PersistentDataType.BYTE, (byte) 0) != 0);
        plane.ignitionUnlocked(pdc.getOrDefault(keys.ignitionUnlocked, PersistentDataType.BYTE, (byte) 1) != 0);
        plane.headlightOn(pdc.getOrDefault(keys.headlightOn, PersistentDataType.BYTE, (byte) 0) != 0);
        plane.modules(parseModules(pdc.getOrDefault(keys.installedModules, PersistentDataType.STRING, "")));
        plane.cargoBytes(pdc.getOrDefault(keys.cargoBytes, PersistentDataType.BYTE_ARRAY, new byte[0]));
        plane.root(root);
        plane.resetFlightState();
        return plane;
    }

    public void applyPacked(PlaneInstance plane, ItemStack item) throws DataException {
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        if (!PlanePdcKeys.ItemType.PACKED_PLANE.name().equals(pdc.get(keys.itemType, PersistentDataType.STRING))) throw new DataException("not a packed plane");
        UUID planeId = uuid(pdc, keys.planeUuid, "plane UUID");
        UUID owner = uuid(pdc, keys.ownerUuid, "owner UUID");
        if (!planeId.equals(plane.planeUuid()) || !owner.equals(plane.ownerUuid())) throw new DataException("packed identity mismatch");
        double hull = requiredDouble(pdc, keys.hullHealth, "packed hull");
        double fuel = requiredDouble(pdc, keys.fuelUnits, "packed fuel");
        if (!Double.isFinite(hull) || hull < 0 || hull > plane.maxHullHealth()) throw new DataException("packed hull outside range");
        if (!Double.isFinite(fuel) || fuel < 0 || fuel >= 200.0 || fuel > plane.maxFuelUnits()) throw new DataException("packed fuel outside range");
        plane.hullHealth(hull);
        plane.fuelUnits(fuel);
        plane.customName(pdc.getOrDefault(keys.customName, PersistentDataType.STRING, plane.customName()));
        plane.ownerName(pdc.getOrDefault(keys.ownerName, PersistentDataType.STRING, owner.toString()));
        plane.nametagMode(enumValue(NametagMode.class, pdc.getOrDefault(keys.nametagMode, PersistentDataType.STRING, "HOVER_ONLY"), "nametag"));
        plane.accessMode(enumValue(AccessMode.class, pdc.getOrDefault(keys.accessMode, PersistentDataType.STRING, "PRIVATE"), "access"));
        plane.woodStyle(enumValue(WoodStyle.class, pdc.getOrDefault(keys.woodStyle, PersistentDataType.STRING, "SPRUCE"), "wood"));
        plane.wingDye(enumValue(DyeColor.class, pdc.getOrDefault(keys.wingDye, PersistentDataType.STRING, "WHITE"), "wing color"));
        plane.autoRefuel(pdc.getOrDefault(keys.autoRefuel, PersistentDataType.BYTE, (byte) 0) != 0);
        plane.ignitionUnlocked(pdc.getOrDefault(keys.ignitionUnlocked, PersistentDataType.BYTE, (byte) 1) != 0);
        plane.headlightOn(pdc.getOrDefault(keys.headlightOn, PersistentDataType.BYTE, (byte) 0) != 0);
        plane.modules(parseModules(pdc.getOrDefault(keys.installedModules, PersistentDataType.STRING, "")));
        plane.resetFlightState();
    }

    public byte[] encodeCargo(ItemStack[] contents, int slots) throws DataException {
        if (slots < 1 || slots > MAX_SLOTS || contents.length < slots) throw new DataException("invalid cargo slot count");
        try {
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(raw)) {
                output.writeInt(MAGIC);
                output.writeByte(VERSION);
                output.writeShort(slots);
                for (int i = 0; i < slots; i++) {
                    ItemStack item = contents[i];
                    if (item == null || item.getType().isAir()) output.writeInt(0);
                    else {
                        byte[] bytes = item.serializeAsBytes();
                        if (bytes.length == 0 || bytes.length > MAX_ITEM_BYTES) throw new DataException("serialized cargo item too large");
                        output.writeInt(bytes.length);
                        output.write(bytes);
                    }
                }
            }
            if (raw.size() > MAX_DECOMPRESSED_BYTES) throw new DataException("cargo exceeds decompressed limit");
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(result)) { gzip.write(raw.toByteArray()); }
            if (result.size() > MAX_COMPRESSED_BYTES) throw new DataException("cargo exceeds compressed limit");
            return result.toByteArray();
        } catch (IOException exception) {
            throw new DataException("could not encode cargo", exception);
        }
    }

    public ItemStack[] decodeCargo(byte[] encoded, int slots) throws DataException {
        ItemStack[] result = new ItemStack[slots];
        if (encoded == null || encoded.length == 0) return result;
        if (slots < 1 || slots > MAX_SLOTS || encoded.length > MAX_COMPRESSED_BYTES) throw new DataException("invalid cargo envelope");
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(encoded))) {
            byte[] raw = gzip.readNBytes(MAX_DECOMPRESSED_BYTES + 1);
            if (raw.length > MAX_DECOMPRESSED_BYTES || gzip.read() != -1) throw new DataException("cargo exceeds decompression limit");
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(raw));
            if (input.readInt() != MAGIC || input.readUnsignedByte() != VERSION) throw new DataException("unsupported cargo format");
            int storedSlots = input.readUnsignedShort();
            if (storedSlots != slots) throw new DataException("cargo slot count mismatch");
            for (int i = 0; i < slots; i++) {
                int length = input.readInt();
                if (length == 0) continue;
                if (length < 0 || length > MAX_ITEM_BYTES || length > input.available()) throw new DataException("invalid cargo item length");
                result[i] = ItemStack.deserializeBytes(input.readNBytes(length));
                if (result[i].getType().isAir()) throw new DataException("serialized air has nonzero length");
            }
            if (input.read() != -1) throw new DataException("trailing cargo data");
            return result;
        } catch (EOFException exception) {
            throw new DataException("truncated cargo", exception);
        } catch (IOException | IllegalArgumentException exception) {
            throw new DataException("invalid cargo data", exception);
        }
    }

    public static String modulesString(Set<UpgradeModule> modules) {
        return modules.stream().map(Enum::name).reduce((a, b) -> a + "," + b).orElse("");
    }

    public static Set<UpgradeModule> parseModules(String value) throws DataException {
        Set<UpgradeModule> result = EnumSet.noneOf(UpgradeModule.class);
        if (value == null || value.isBlank()) return result;
        String[] split = value.split(",", -1);
        if (split.length > 3) throw new DataException("too many modules");
        for (String name : split) {
            try {
                if (!result.add(UpgradeModule.valueOf(name))) throw new DataException("duplicate module");
            } catch (IllegalArgumentException exception) {
                throw new DataException("unknown module", exception);
            }
        }
        return result;
    }

    private static UUID uuid(PersistentDataContainer pdc, org.bukkit.NamespacedKey key, String label) throws DataException {
        try { return UUID.fromString(pdc.get(key, PersistentDataType.STRING)); }
        catch (RuntimeException exception) { throw new DataException("invalid " + label, exception); }
    }

    private static double requiredDouble(PersistentDataContainer pdc, org.bukkit.NamespacedKey key, String label) throws DataException {
        Double value = pdc.get(key, PersistentDataType.DOUBLE);
        if (value == null) throw new DataException("missing " + label);
        return value;
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value, String label) throws DataException {
        try { return Enum.valueOf(type, value); }
        catch (RuntimeException exception) { throw new DataException("invalid " + label, exception); }
    }

    public static final class DataException extends Exception {
        private static final long serialVersionUID = 1L;
        public DataException(String message) { super(message); }
        public DataException(String message, Throwable cause) { super(message, cause); }
    }
}
