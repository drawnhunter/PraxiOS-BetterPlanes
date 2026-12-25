package de.praxios.planes.crafting;

import de.praxios.planes.core.config.ConfigManager;
import de.praxios.planes.model.CraftPartType;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.model.WoodStyle;
import de.praxios.planes.storage.PlanePdcKeys;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PlaneRecipeRegistry {
    public record RecipeSpec(NamespacedKey key, String group, ItemStack result, String[] shape, Map<Character, List<ItemStack>> choices) {
        public ItemStack[] displayMatrix() {
            ItemStack[] matrix = new ItemStack[9];
            for (int row = 0; row < 3; row++) for (int column = 0; column < 3; column++) {
                char symbol = shape[row].charAt(column);
                if (symbol != '_') matrix[row * 3 + column] = choices.get(symbol).getFirst();
            }
            return matrix;
        }
    }

    private final Plugin plugin;
    private final PlaneItemFactory items;
    private final ConfigManager config;
    private final Map<NamespacedKey, RecipeSpec> recipes = new LinkedHashMap<>();

    public PlaneRecipeRegistry(Plugin plugin, PlaneItemFactory items, ConfigManager config) {
        this.plugin = plugin;
        this.items = items;
        this.config = config;
    }

    public void registerAll() {
        unregisterAll();
        if (!config.recipesEnabled()) return;
        if (config.recipeGroup("parts")) registerParts();
        if (config.recipeGroup("kits")) registerKits();
        if (config.recipeGroup("tools")) registerTools();
        if (config.recipeGroup("modules")) registerModules();
        if (config.recipeGroup("beacons")) registerBeacons();
    }

    private void registerBeacons() {
        register("airfield_beacon", "beacons", items.createAirfieldBeacon(), new String[]{"_R_", "CMC", "IBI"}, choices(
                'R', vanilla(Material.REDSTONE_TORCH), 'C', vanilla(Material.COPPER_INGOT), 'M', vanilla(Material.COMPASS),
                'I', vanilla(Material.IRON_INGOT), 'B', vanilla(Material.COPPER_BLOCK)));
    }

    public void unregisterAll() {
        for (NamespacedKey key : recipes.keySet()) Bukkit.removeRecipe(key);
        recipes.clear();
    }

    private void registerParts() {
        register("part_propeller", "parts", items.createPart(CraftPartType.PROPELLER, WoodStyle.SPRUCE, DyeColor.WHITE, 1),
                new String[]{"_I_", "SCS", "_I_"}, choices(
                'I', vanilla(Material.IRON_INGOT), 'S', vanilla(Tag.WOODEN_SLABS.getValues()), 'C', vanilla(Material.COPPER_BLOCK)));
        register("part_wing_set", "parts", items.createPart(CraftPartType.WING_SET, WoodStyle.SPRUCE, DyeColor.WHITE, 1),
                new String[]{"SSS", "WWW", "TLT"}, choices(
                'S', vanilla(Tag.WOODEN_SLABS.getValues()), 'W', vanilla(Tag.WOOL.getValues()), 'T', vanilla(Material.STICK), 'L', vanilla(Material.LEATHER)));
        register("part_fuselage", "parts", items.createPart(CraftPartType.FUSELAGE, WoodStyle.SPRUCE, DyeColor.WHITE, 1),
                new String[]{"PGP", "PLP", "IPI"}, choices(
                'P', vanilla(Arrays.stream(WoodStyle.values()).map(WoodStyle::planks).toList()), 'G', vanilla(Material.GLASS),
                'L', vanilla(Material.LEATHER), 'I', vanilla(Material.IRON_INGOT)));
        register("part_light_engine", "parts", items.createPart(CraftPartType.LIGHT_ENGINE, WoodStyle.SPRUCE, DyeColor.WHITE, 1),
                new String[]{"CPC", "IRI", "CBC"}, choices(
                'C', vanilla(Material.COPPER_INGOT), 'P', vanilla(Material.PISTON), 'I', vanilla(Material.IRON_INGOT),
                'R', vanilla(Material.REDSTONE_BLOCK), 'B', vanilla(Material.BLAST_FURNACE)));
        register("part_heavy_twin_engine", "parts", items.createPart(CraftPartType.HEAVY_TWIN_ENGINE, WoodStyle.SPRUCE, DyeColor.WHITE, 1),
                new String[]{"IKI", "EDE", "ZCZ"}, choices(
                'I', vanilla(Material.IRON_BLOCK), 'K', vanilla(Material.COMPARATOR), 'E', custom(items.createPart(CraftPartType.LIGHT_ENGINE, WoodStyle.SPRUCE, DyeColor.WHITE, 1)),
                'D', vanilla(Material.DIAMOND), 'Z', vanilla(Material.BLAZE_ROD), 'C', vanilla(Material.COPPER_BLOCK)));
    }

    private void registerKits() {
        List<ItemStack> propellers = custom(items.createPart(CraftPartType.PROPELLER, WoodStyle.SPRUCE, DyeColor.WHITE, 1));
        List<ItemStack> wings = new ArrayList<>();
        for (DyeColor dye : DyeColor.values()) wings.add(items.createPart(CraftPartType.WING_SET, WoodStyle.SPRUCE, dye, 1));
        List<ItemStack> fuselages = new ArrayList<>();
        for (WoodStyle wood : WoodStyle.values()) fuselages.add(items.createPart(CraftPartType.FUSELAGE, wood, DyeColor.WHITE, 1));
        List<ItemStack> light = custom(items.createPart(CraftPartType.LIGHT_ENGINE, WoodStyle.SPRUCE, DyeColor.WHITE, 1));
        List<ItemStack> heavy = custom(items.createPart(CraftPartType.HEAVY_TWIN_ENGINE, WoodStyle.SPRUCE, DyeColor.WHITE, 1));

        register("kit_gyrocopter", "kits", items.createKit(PlaneClass.GYROCOPTER, WoodStyle.SPRUCE, DyeColor.WHITE), new String[]{"IPI", "GFE", "KCP"}, choices(
                'I', vanilla(Material.IRON_INGOT), 'P', propellers, 'G', vanilla(Material.TINTED_GLASS), 'F', fuselages,
                'E', light, 'K', vanilla(Material.IRON_CHAIN), 'C', vanilla(Material.COMPASS)));
        register("kit_scout_biplane", "kits", items.createKit(PlaneClass.SCOUT_BIPLANE, WoodStyle.SPRUCE, DyeColor.WHITE), new String[]{"_W_", "PEF", "IWC"}, choices(
                'W', wings, 'P', propellers, 'E', light, 'F', fuselages, 'I', vanilla(Material.IRON_INGOT), 'C', vanilla(Material.COMPASS)));
        register("kit_floatplane", "kits", items.createKit(PlaneClass.FLOATPLANE, WoodStyle.SPRUCE, DyeColor.WHITE), new String[]{"WCW", "PEF", "BHB"}, choices(
                'W', wings, 'C', vanilla(Material.COMPASS), 'P', propellers, 'E', light, 'F', fuselages,
                'B', vanilla(Tag.ITEMS_BOATS.getValues()), 'H', vanilla(Material.CHEST)));
        register("kit_cargo_twin", "kits", items.createKit(PlaneClass.CARGO_TWIN, WoodStyle.SPRUCE, DyeColor.WHITE), new String[]{"PWH", "MFC", "PWH"}, choices(
                'P', propellers, 'W', wings, 'H', vanilla(Material.CHEST), 'M', heavy, 'F', fuselages, 'C', vanilla(Material.COMPASS)));
    }

    private void registerTools() {
        register("repair_wrench", "tools", items.createWrench(), new String[]{"I_I", "_C_", "_L_"}, choices(
                'I', vanilla(Material.IRON_INGOT), 'C', vanilla(Material.COPPER_INGOT), 'L', vanilla(Material.LEATHER)));
    }

    private void registerModules() {
        register("module_extra_fuel_tank", "modules", items.createModule(UpgradeModule.EXTRA_FUEL_TANK), new String[]{"CHC", "CBC", "CIC"}, choices(
                'C', vanilla(Material.COPPER_INGOT), 'H', vanilla(Material.HONEYCOMB), 'B', vanilla(Material.BUCKET), 'I', vanilla(Material.IRON_BLOCK)));
        register("module_reinforced_propeller", "modules", items.createModule(UpgradeModule.REINFORCED_PROPELLER), new String[]{"_D_", "APA", "I_I"}, choices(
                'D', vanilla(Material.DIAMOND), 'A', vanilla(Material.AMETHYST_SHARD),
                'P', custom(items.createPart(CraftPartType.PROPELLER, WoodStyle.SPRUCE, DyeColor.WHITE, 1)), 'I', vanilla(Material.IRON_INGOT)));
        register("module_amphibious_floats", "modules", items.createModule(UpgradeModule.AMPHIBIOUS_FLOATS), new String[]{"CHC", "BCB", "___"}, choices(
                'C', vanilla(Material.COPPER_INGOT), 'H', vanilla(Material.HONEYCOMB), 'B', vanilla(Tag.ITEMS_BOATS.getValues())));
        register("module_emergency_parachute_a", "modules", items.createModule(UpgradeModule.EMERGENCY_PARACHUTE), new String[]{"PPP", "SLS", "S_S"}, choices(
                'P', vanilla(Material.PHANTOM_MEMBRANE), 'S', vanilla(Material.STRING), 'L', vanilla(Material.LEATHER)));
        register("module_emergency_parachute_b", "modules", items.createModule(UpgradeModule.EMERGENCY_PARACHUTE), new String[]{"WFW", "SLS", "S_S"}, choices(
                'W', vanilla(Tag.WOOL.getValues()), 'F', vanilla(Material.FEATHER), 'S', vanilla(Material.STRING), 'L', vanilla(Material.LEATHER)));
        register("module_autopilot_stabilizer", "modules", items.createModule(UpgradeModule.AUTOPILOT_STABILIZER), new String[]{"_G_", "CKU", "_G_"}, choices(
                'G', vanilla(Material.GOLD_INGOT), 'C', vanilla(Material.COMPARATOR), 'K', vanilla(Material.COMPASS), 'U', vanilla(Material.CLOCK)));
    }

    private Map<Character, List<ItemStack>> choices(Object... entries) {
        if (entries.length % 2 != 0) throw new IllegalArgumentException("Choices must be pairs");
        Map<Character, List<ItemStack>> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            if (!(entries[i + 1] instanceof List<?> list)) throw new IllegalArgumentException("Choice values must be item lists");
            result.put((Character) entries[i], list.stream().map(ItemStack.class::cast).toList());
        }
        return Collections.unmodifiableMap(result);
    }

    private static List<ItemStack> vanilla(Material... materials) {
        return Arrays.stream(materials).map(ItemStack::of).toList();
    }

    private static List<ItemStack> vanilla(Collection<Material> materials) {
        return materials.stream().sorted(java.util.Comparator.comparingInt(material -> material == Material.WHITE_WOOL ? -1 : 0)).map(ItemStack::of).toList();
    }

    private static List<ItemStack> custom(ItemStack... values) { return List.of(values); }

    private void register(String id, String group, ItemStack result, String[] shape, Map<Character, List<ItemStack>> choices) {
        NamespacedKey key = new NamespacedKey(plugin, id);
        ShapedRecipe recipe = new ShapedRecipe(key, result);
        recipe.shape(shape);
        for (var entry : choices.entrySet()) {
            List<ItemStack> values = entry.getValue();
            boolean custom = values.stream().anyMatch(items::isCustom);
            recipe.setIngredient(entry.getKey(), custom ? RecipeChoice.exactChoice(values) : new RecipeChoice.MaterialChoice(values.stream().map(ItemStack::getType).toList()));
        }
        Bukkit.addRecipe(recipe);
        recipes.put(key, new RecipeSpec(key, group, result, shape, choices));
    }

    public RecipeSpec spec(NamespacedKey key) { return recipes.get(key); }
    public Collection<RecipeSpec> specs() { return List.copyOf(recipes.values()); }

    public ItemStack validateAndResult(NamespacedKey key, CraftingInventory inventory) {
        RecipeSpec spec = recipes.get(key);
        if (spec == null) return null;
        ItemStack[] matrix = inventory.getMatrix();
        if (matrix.length < 9) return null;
        for (int row = 0; row < 3; row++) for (int column = 0; column < 3; column++) {
            char symbol = spec.shape()[row].charAt(column);
            ItemStack actual = matrix[row * 3 + column];
            if (symbol == '_') {
                if (actual != null && !actual.getType().isAir()) return null;
                continue;
            }
            List<ItemStack> accepted = spec.choices().get(symbol);
            if (actual == null || actual.getType().isAir() || accepted == null || accepted.stream().noneMatch(expected -> matches(expected, actual))) return null;
        }
        ItemStack result = spec.result().clone();
        if (key.getKey().equals("part_wing_set")) {
            DyeColor dye = commonWool(matrix[3], matrix[4], matrix[5]);
            return items.createPart(CraftPartType.WING_SET, WoodStyle.SPRUCE, dye, 1);
        }
        if (key.getKey().equals("part_fuselage")) {
            WoodStyle style = commonWood(matrix[0], matrix[2], matrix[3], matrix[5], matrix[7]);
            return items.createPart(CraftPartType.FUSELAGE, style, DyeColor.WHITE, 1);
        }
        if (spec.group().equals("kits")) {
            ItemStack fuselage = firstCustom(matrix, CraftPartType.FUSELAGE);
            ItemStack wing = firstCustom(matrix, CraftPartType.WING_SET);
            if (fuselage == null) return null;
            PlaneClass type = items.planeClass(result);
            DyeColor dye = wing == null ? DyeColor.WHITE : items.wingDye(wing);
            return items.createKit(type, items.woodStyle(fuselage), dye);
        }
        return result;
    }

    private boolean matches(ItemStack expected, ItemStack actual) {
        return items.isCustom(expected) ? expected.isSimilar(actual) : items.isPureVanillaIngredient(actual) && expected.getType() == actual.getType();
    }

    private ItemStack firstCustom(ItemStack[] matrix, CraftPartType type) {
        for (ItemStack item : matrix) if (items.partType(item) == type) return item;
        return null;
    }

    private static DyeColor commonWool(ItemStack... wool) {
        if (wool.length == 0 || wool[0] == null) return DyeColor.WHITE;
        Material material = wool[0].getType();
        for (ItemStack item : wool) if (item == null || item.getType() != material) return DyeColor.WHITE;
        String name = material.name();
        if (!name.endsWith("_WOOL")) return DyeColor.WHITE;
        try { return DyeColor.valueOf(name.substring(0, name.length() - 5)); }
        catch (IllegalArgumentException exception) { return DyeColor.WHITE; }
    }

    private static WoodStyle commonWood(ItemStack... planks) {
        if (planks.length == 0 || planks[0] == null) return WoodStyle.SPRUCE;
        WoodStyle style = WoodStyle.fromPlanks(planks[0].getType());
        if (style == null) return WoodStyle.SPRUCE;
        for (ItemStack item : planks) if (item == null || item.getType() != planks[0].getType()) return WoodStyle.SPRUCE;
        return style;
    }
}
