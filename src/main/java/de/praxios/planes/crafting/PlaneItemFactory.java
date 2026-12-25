package de.praxios.planes.crafting;

import de.praxios.planes.core.config.ConfigManager;
import de.praxios.planes.hook.CannabisCraftFuelHook;
import de.praxios.planes.model.CraftPartType;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.model.WoodStyle;
import de.praxios.planes.storage.PlanePdcKeys;
import de.praxios.planes.storage.PlanePdcSerializer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class PlaneItemFactory {
    private final PlanePdcKeys keys;
    private final ConfigManager config;

    public PlaneItemFactory(PlanePdcKeys keys, ConfigManager config) {
        this.keys = keys;
        this.config = config;
    }

    public ItemStack createPart(CraftPartType type, WoodStyle wood, DyeColor dye, int amount) {
        Material carrier = type == CraftPartType.FUSELAGE ? wood.boat() : type.carrier();
        ItemStack item = ItemStack.of(carrier, Math.clamp(amount, 1, 16));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name(type.englishName(), NamedTextColor.GOLD));
        List<Component> lore = new ArrayList<>();
        lore.add(text("Better Planes crafting part", NamedTextColor.DARK_GRAY));
        if (type == CraftPartType.FUSELAGE) lore.add(text("Wood: " + wood.name(), NamedTextColor.GRAY));
        if (type == CraftPartType.WING_SET) lore.add(text("Wing color: " + dye.name(), NamedTextColor.GRAY));
        meta.lore(lore);
        meta.setMaxStackSize(16);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keys.itemType, PersistentDataType.STRING, PlanePdcKeys.ItemType.CRAFT_PART.name());
        pdc.set(keys.partType, PersistentDataType.STRING, type.name());
        if (type == CraftPartType.FUSELAGE) pdc.set(keys.woodStyle, PersistentDataType.STRING, wood.name());
        if (type == CraftPartType.WING_SET) pdc.set(keys.wingDye, PersistentDataType.STRING, dye.name());
        applyModel(meta, type.name());
        if (meta instanceof LeatherArmorMeta leather) {
            leather.setColor(dye.getColor());
            leather.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_DYE);
        }
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createKit(PlaneClass type, WoodStyle wood, DyeColor dye) {
        Material carrier = switch (type) {
            case GYROCOPTER, SCOUT_BIPLANE -> Material.MINECART;
            case FLOATPLANE -> Material.OAK_CHEST_BOAT;
            case CARGO_TWIN -> Material.CHEST_MINECART;
        };
        ItemStack item = ItemStack.of(carrier);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name(type.englishName() + " Kit", NamedTextColor.GOLD));
        meta.lore(List.of(text("Place on suitable ground or water", NamedTextColor.GRAY),
                text("Wood: " + wood.name() + " | Wings: " + dye.name(), NamedTextColor.DARK_GRAY)));
        meta.setMaxStackSize(1);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keys.itemType, PersistentDataType.STRING, PlanePdcKeys.ItemType.PLANE_KIT.name());
        pdc.set(keys.planeClass, PersistentDataType.STRING, type.name());
        pdc.set(keys.woodStyle, PersistentDataType.STRING, wood.name());
        pdc.set(keys.wingDye, PersistentDataType.STRING, dye.name());
        applyModel(meta, type.name());
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createPackedPlane(PlaneInstance plane) {
        ItemStack item = ItemStack.of(Material.CHEST_MINECART);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name(plane.customName() + " (Packed)", NamedTextColor.GOLD));
        meta.lore(List.of(text(plane.planeClass().englishName(), NamedTextColor.GRAY),
                text("Owner: " + plane.ownerName(), NamedTextColor.DARK_GRAY),
                text("Hull: " + plane.hullHealth() + "/" + plane.maxHullHealth(), NamedTextColor.GRAY),
                text("Remaining fuel: " + plane.fuelUnits(), NamedTextColor.GRAY)));
        meta.setMaxStackSize(1);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keys.itemType, PersistentDataType.STRING, PlanePdcKeys.ItemType.PACKED_PLANE.name());
        pdc.set(keys.planeUuid, PersistentDataType.STRING, plane.planeUuid().toString());
        pdc.set(keys.planeClass, PersistentDataType.STRING, plane.planeClass().name());
        pdc.set(keys.ownerUuid, PersistentDataType.STRING, plane.ownerUuid().toString());
        pdc.set(keys.ownerName, PersistentDataType.STRING, plane.ownerName());
        pdc.set(keys.customName, PersistentDataType.STRING, plane.customName());
        pdc.set(keys.nametagMode, PersistentDataType.STRING, plane.nametagMode().name());
        pdc.set(keys.accessMode, PersistentDataType.STRING, plane.accessMode().name());
        pdc.set(keys.hullHealth, PersistentDataType.DOUBLE, plane.hullHealth());
        pdc.set(keys.fuelUnits, PersistentDataType.DOUBLE, plane.fuelUnits());
        pdc.set(keys.installedModules, PersistentDataType.STRING, PlanePdcSerializer.modulesString(plane.modules()));
        pdc.set(keys.autoRefuel, PersistentDataType.BYTE, (byte) (plane.autoRefuel() ? 1 : 0));
        pdc.set(keys.ignitionUnlocked, PersistentDataType.BYTE, (byte) (plane.ignitionUnlocked() ? 1 : 0));
        pdc.set(keys.headlightOn, PersistentDataType.BYTE, (byte) (plane.headlightOn() ? 1 : 0));
        pdc.set(keys.woodStyle, PersistentDataType.STRING, plane.woodStyle().name());
        pdc.set(keys.wingDye, PersistentDataType.STRING, plane.wingDye().name());
        applyModel(meta, "PACKED_PLANE");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createModule(UpgradeModule module) {
        ItemStack item = ItemStack.of(module.carrier());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name(module.englishName(), NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(text("Better Planes upgrade module", NamedTextColor.DARK_GRAY), text(switch (module) {
            case EXTRA_FUEL_TANK -> "+75% fuel capacity";
            case REINFORCED_PROPELLER -> "+15% maximum speed, +20% climb rate";
            case AMPHIBIOUS_FLOATS -> "Water takeoff and landing";
            case EMERGENCY_PARACHUTE -> "15 seconds slow falling on emergency exit";
            case AUTOPILOT_STABILIZER -> "Heading and altitude hold";
        }, NamedTextColor.GRAY)));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(keys.itemType, PersistentDataType.STRING, PlanePdcKeys.ItemType.UPGRADE_MODULE.name());
        meta.getPersistentDataContainer().set(keys.moduleId, PersistentDataType.STRING, module.name());
        applyModel(meta, module.name());
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createAirfieldBeacon() {
        ItemStack item = ItemStack.of(Material.PISTON);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name("Airfield Radio Beacon", NamedTextColor.GOLD));
        meta.lore(List.of(text("Place upright and power with redstone", NamedTextColor.GRAY),
                text("Right-click: configure beacon", NamedTextColor.DARK_GRAY)));
        meta.setMaxStackSize(16);
        meta.getPersistentDataContainer().set(keys.itemType, PersistentDataType.STRING, PlanePdcKeys.ItemType.AIRFIELD_BEACON.name());
        applyModel(meta, "AIRFIELD_BEACON");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createWrench() {
        ItemStack item = ItemStack.of(Material.SHEARS);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name("Repair Wrench", NamedTextColor.GOLD));
        meta.lore(List.of(text("Repair and safely disassemble planes", NamedTextColor.GRAY)));
        meta.setMaxStackSize(1);
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        meta.getPersistentDataContainer().set(keys.itemType, PersistentDataType.STRING, PlanePdcKeys.ItemType.REPAIR_WRENCH.name());
        applyModel(meta, "REPAIR_WRENCH");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createPilotBook() {
        ItemStack item = ItemStack.of(Material.KNOWLEDGE_BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<gold>✈ PraxiOS Piloten-Kompendium</gold>"));
        meta.lore(List.of(text("Right-click: open the Aviation Hub", NamedTextColor.GRAY)));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(keys.itemType, PersistentDataType.STRING, PlanePdcKeys.ItemType.PILOT_MENU_BOOK.name());
        applyModel(meta, "PILOT_BOOK");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createHelpBook() {
        ItemStack item = ItemStack.of(Material.WRITTEN_BOOK);
        item.editMeta(meta -> {
            org.bukkit.inventory.meta.BookMeta book = (org.bukkit.inventory.meta.BookMeta) meta;
            book.title(Component.text("Better Planes"));
            book.author(Component.text("PraxiOS"));
            Component first = Component.text("Better Planes\n\n", NamedTextColor.GOLD)
                    .append(Component.text("Open Aviation Hub", NamedTextColor.BLUE)
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/bp")))
                    .append(Component.newline()).append(Component.newline())
                    .append(Component.text("F = dashboard\nShift = dismount only\nShift-right-click = dashboard on foot."));
            Component second = Component.text("COMFORT\nW: motor + throttle\nS: brake/reverse\nSpace: up\nCtrl: down\n\nPILOT\nCtrl: motor + throttle\nSpace: brake/reverse\nW: nose up\nS: nose down\n\nSpace + Ctrl: autopilot\n/bp control <comfort|pilot>");
            Component third = Component.text("BEACONS & DOCKS\n\nPlace an upright piston beacon. Lever = on/off. Right-click to configure. Use /bp nav for GPS.\n\nDocks: Hopper -> Copper = fuel, Hopper -> Iron = load. Floor hopper or hopper under iron = unload. Lever on hopper stops transfers.");
            book.addPages(first, second, third);
        });
        return item;
    }

    private void applyModel(ItemMeta meta, String id) {
        var component = meta.getCustomModelDataComponent();
        component.setStrings(List.of(config.modelKey(id)));
        component.setFloats(List.of(config.modelId(id)));
        meta.setCustomModelDataComponent(component);
    }

    private static Component name(String value, NamedTextColor color) { return Component.text(value, color).decoration(TextDecoration.ITALIC, false); }
    private static Component text(String value, NamedTextColor color) { return name(value, color); }

    public PlanePdcKeys.ItemType itemType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String value = item.getItemMeta().getPersistentDataContainer().get(keys.itemType, PersistentDataType.STRING);
        try { return value == null ? null : PlanePdcKeys.ItemType.valueOf(value); }
        catch (IllegalArgumentException exception) { return null; }
    }

    public CraftPartType partType(ItemStack item) {
        if (itemType(item) != PlanePdcKeys.ItemType.CRAFT_PART) return null;
        try { return CraftPartType.valueOf(item.getItemMeta().getPersistentDataContainer().get(keys.partType, PersistentDataType.STRING)); }
        catch (RuntimeException exception) { return null; }
    }

    public UpgradeModule moduleType(ItemStack item) {
        if (itemType(item) != PlanePdcKeys.ItemType.UPGRADE_MODULE) return null;
        try { return UpgradeModule.valueOf(item.getItemMeta().getPersistentDataContainer().get(keys.moduleId, PersistentDataType.STRING)); }
        catch (RuntimeException exception) { return null; }
    }

    public PlaneClass planeClass(ItemStack item) {
        PlanePdcKeys.ItemType type = itemType(item);
        if (type != PlanePdcKeys.ItemType.PLANE_KIT && type != PlanePdcKeys.ItemType.PACKED_PLANE) return null;
        try { return PlaneClass.valueOf(item.getItemMeta().getPersistentDataContainer().get(keys.planeClass, PersistentDataType.STRING)); }
        catch (RuntimeException exception) { return null; }
    }

    public WoodStyle woodStyle(ItemStack item) {
        if (!item.hasItemMeta()) return WoodStyle.SPRUCE;
        try { return WoodStyle.valueOf(item.getItemMeta().getPersistentDataContainer().getOrDefault(keys.woodStyle, PersistentDataType.STRING, "SPRUCE")); }
        catch (RuntimeException exception) { return WoodStyle.SPRUCE; }
    }

    public DyeColor wingDye(ItemStack item) {
        if (!item.hasItemMeta()) return DyeColor.WHITE;
        try { return DyeColor.valueOf(item.getItemMeta().getPersistentDataContainer().getOrDefault(keys.wingDye, PersistentDataType.STRING, "WHITE")); }
        catch (RuntimeException exception) { return DyeColor.WHITE; }
    }

    public boolean isWrench(ItemStack item) { return itemType(item) == PlanePdcKeys.ItemType.REPAIR_WRENCH; }
    public boolean isCustom(ItemStack item) { return itemType(item) != null; }
    public boolean isProtectedStorageItem(ItemStack item) {
        PlanePdcKeys.ItemType type = itemType(item);
        return type == PlanePdcKeys.ItemType.PLANE_KIT || type == PlanePdcKeys.ItemType.PACKED_PLANE;
    }

    public boolean isPureVanillaIngredient(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return false;
        ItemStack canonical = ItemStack.of(stack.getType());
        return canonical.isSimilar(stack);
    }

    public boolean consumePureVanilla(Inventory inventory, Predicate<Material> accepted, int amount) {
        if (amount <= 0) return true;
        int available = 0;
        for (ItemStack stack : inventory.getContents()) {
            if (stack != null && accepted.test(stack.getType()) && isPureVanillaIngredient(stack)) {
                if (Integer.MAX_VALUE - available < stack.getAmount()) { available = Integer.MAX_VALUE; break; }
                available += stack.getAmount();
            }
        }
        if (available < amount) return false;
        int remaining = amount;
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || !accepted.test(stack.getType()) || !isPureVanillaIngredient(stack)) continue;
            int consumed = Math.min(remaining, stack.getAmount());
            int left = stack.getAmount() - consumed;
            if (left == 0) contents[i] = null;
            else { stack = stack.clone(); stack.setAmount(left); contents[i] = stack; }
            remaining -= consumed;
        }
        if (remaining != 0) throw new IllegalStateException("Atomic vanilla consumption changed during synchronous operation");
        inventory.setContents(contents);
        return true;
    }

    public int countPureVanilla(Inventory inventory, Predicate<Material> accepted) {
        int count = 0;
        for (ItemStack stack : inventory.getContents()) if (stack != null && accepted.test(stack.getType()) && isPureVanillaIngredient(stack)) count += stack.getAmount();
        return count;
    }

    public boolean consumePart(Inventory inventory, CraftPartType type, int amount) {
        return consumeMatching(inventory, stack -> partType(stack) == type, amount);
    }

    public boolean consumeMatching(Inventory inventory, Predicate<ItemStack> accepted, int amount) {
        if (amount <= 0) return true;
        int available = 0;
        for (ItemStack stack : inventory.getContents()) if (stack != null && accepted.test(stack)) available += stack.getAmount();
        if (available < amount) return false;
        int remaining = amount;
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || !accepted.test(stack)) continue;
            int consumed = Math.min(remaining, stack.getAmount());
            if (consumed == stack.getAmount()) contents[i] = null;
            else { stack = stack.clone(); stack.setAmount(stack.getAmount() - consumed); contents[i] = stack; }
            remaining -= consumed;
        }
        inventory.setContents(contents);
        return true;
    }

    public int fuelValue(ItemStack stack, CannabisCraftFuelHook cannabis) {
        int bio = cannabis == null ? 0 : cannabis.getBioFuelUnits(stack);
        if (bio > 0) return bio;
        return isPureVanillaIngredient(stack) ? config.fuelValue(stack.getType()) : 0;
    }

    public void give(Player player, ItemStack item) {
        Map<Integer, ItemStack> left = player.getInventory().addItem(item);
        for (ItemStack remaining : left.values()) player.getWorld().dropItemNaturally(player.getLocation(), remaining);
    }
}
