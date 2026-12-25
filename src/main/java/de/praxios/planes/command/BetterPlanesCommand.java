package de.praxios.planes.command;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.trust.TrustPermission;
import de.praxios.planes.core.ui.ChatRenameSession;
import de.praxios.planes.gui.FleetOverviewGui;
import de.praxios.planes.gui.RecipeCatalogGui;
import de.praxios.planes.model.ControlProfile;
import de.praxios.planes.model.CraftPartType;
import de.praxios.planes.model.PlaneClass;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.model.WoodStyle;
import de.praxios.planes.physics.PlaneManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class BetterPlanesCommand implements CommandExecutor, TabCompleter, Listener {
    private final PraxiOSBetterPlanesPlugin plugin;

    public BetterPlanesCommand(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("praxios.planes.use") && !sender.hasPermission("praxios.planes.admin")) { plugin.messages().send(sender, "no-permission"); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("fleet")) {
            Player player = player(sender); if (player == null) return true;
            plugin.guiManager().open(player, new de.praxios.planes.gui.AviationHubGui(plugin)); return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> sender.sendMessage(plugin.messages().list("help"));
            case "recipes" -> { Player player = player(sender); if (player != null) plugin.guiManager().open(player, new RecipeCatalogGui(plugin)); }
            case "nav" -> navigation(sender, args);
            case "book" -> book(sender);
            case "control" -> control(sender, args);
            case "accept" -> { Player player = player(sender); if (player != null) plugin.transfers().accept(player); }
            case "deny" -> { Player player = player(sender); if (player != null) plugin.transfers().deny(player); }
            case "give" -> give(sender, args);
            case "part" -> part(sender, args);
            case "module" -> module(sender, args);
            case "wrench" -> wrench(sender, args);
            case "inspect" -> inspect(sender, args);
            case "repair" -> repair(sender);
            case "reload" -> reload(sender);
            case "rename" -> {
                if (args.length == 2 && args[1].equalsIgnoreCase("cancel") && sender instanceof Player player) {
                    ChatRenameSession session = plugin.guiManager().renameSessions().get(player.getUniqueId());
                    if (session != null) session.cancel(true);
                }
            }
            default -> sender.sendMessage(plugin.messages().list("help"));
        }
        return true;
    }

    private void control(CommandSender sender, String[] args) {
        Player player = player(sender); if (player == null) return;
        if (args.length != 2) { plugin.messages().send(sender, "invalid-control"); return; }
        try {
            ControlProfile profile = ControlProfile.valueOf(args[1].toUpperCase(Locale.ROOT));
            plugin.planeManager().controlProfile(player, profile);
            plugin.messages().send(player, "control-saved", Map.of("profile", profile.name()));
        } catch (IllegalArgumentException exception) { plugin.messages().send(sender, "invalid-control"); }
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3) return;
        int amount = 1;
        WoodStyle wood = WoodStyle.SPRUCE;
        DyeColor dye = DyeColor.WHITE;
        try {
            for (int i = 3; i < args.length; i++) {
                String value = args[i];
                if (value.matches("-?\\d+")) amount = Math.max(1, Integer.parseInt(value));
                else {
                    try { wood = WoodStyle.valueOf(value.toUpperCase(Locale.ROOT)); }
                    catch (IllegalArgumentException ignoredWood) { dye = DyeColor.valueOf(value.toUpperCase(Locale.ROOT)); }
                }
            }
            giveResolved(sender, args[1], args[2], amount, wood, dye);
        } catch (NumberFormatException exception) { plugin.messages().send(sender, "invalid-number"); }
        catch (IllegalArgumentException exception) { plugin.messages().send(sender, "invalid-part"); }
    }

    private void part(CommandSender sender, String[] args) {
        if (args.length < 3) return;
        try {
            int amount = args.length >= 4 ? Math.max(1, Integer.parseInt(args[3])) : 1;
            giveResolved(sender, args[1], args[2], amount, WoodStyle.SPRUCE, DyeColor.WHITE);
        } catch (NumberFormatException exception) { plugin.messages().send(sender, "invalid-number"); }
    }

    private void module(CommandSender sender, String[] args) {
        if (args.length != 3) return;
        giveResolved(sender, args[1], args[2], 1, WoodStyle.SPRUCE, DyeColor.WHITE);
    }

    private void wrench(CommandSender sender, String[] args) {
        if (args.length != 2) return;
        giveResolved(sender, args[1], "repair_wrench", 1, WoodStyle.SPRUCE, DyeColor.WHITE);
    }

    private void giveResolved(CommandSender sender, String playerName, String itemId, int amount, WoodStyle wood, DyeColor dye) {
        if (!admin(sender)) return;
        Player target = Bukkit.getPlayerExact(playerName);
        if (target == null) { plugin.messages().send(sender, "player-not-found"); return; }
        ItemStack item = createItem(itemId, wood, dye);
        if (item == null) { plugin.messages().send(sender, "invalid-part"); return; }
        item.setAmount(Math.clamp(amount, 1, item.getMaxStackSize()));
        plugin.items().give(target, item);
        plugin.messages().send(sender, "give-success", Map.of("item", itemId.toLowerCase(Locale.ROOT), "player", target.getName()));
    }

    private ItemStack createItem(String rawId, WoodStyle wood, DyeColor dye) {
        String id = rawId.toLowerCase(Locale.ROOT);
        String kitId = id.startsWith("kit_") ? id.substring(4) : id;
        for (PlaneClass type : PlaneClass.values()) if (type.name().equalsIgnoreCase(kitId)) return plugin.items().createKit(type, wood, dye);
        for (CraftPartType type : CraftPartType.values()) if (type.name().equalsIgnoreCase(id)) return plugin.items().createPart(type, wood, dye, 1);
        String moduleId = id.startsWith("module_") ? id.substring(7) : id;
        for (UpgradeModule type : UpgradeModule.values()) if (type.name().equalsIgnoreCase(moduleId)) return plugin.items().createModule(type);
        return switch (id) {
            case "repair_wrench" -> plugin.items().createWrench();
            case "pilot_book" -> plugin.items().createPilotBook();
            case "help_book" -> plugin.items().createHelpBook();
            case "airfield_beacon" -> plugin.items().createAirfieldBeacon();
            default -> null;
        };
    }

    private void inspect(CommandSender sender, String[] args) {
        if (!admin(sender)) return;
        Player player = player(sender); if (player == null) return;
        if (args.length != 2) return;
        Player online = Bukkit.getPlayerExact(args[1]);
        UUID id = online == null ? Bukkit.getOfflinePlayer(args[1]).getUniqueId() : online.getUniqueId();
        plugin.guiManager().open(player, new FleetOverviewGui(plugin, id, true));
    }

    private void repair(CommandSender sender) {
        if (!admin(sender)) return;
        Player player = player(sender); if (player == null) return;
        PlaneManager.ManagedPlane managed = plugin.planeManager().targeted(player, 6);
        if (managed == null) { plugin.messages().send(player, "not-looking"); return; }
        managed.plane().maxHullHealth(plugin.config().settings(managed.plane().planeClass()).maxHull());
        managed.plane().hullHealth(managed.plane().maxHullHealth());
        managed.plane().fuelUnits(managed.plane().maxFuelUnits());
        managed.plane().ignitionUnlocked(true);
        plugin.planeManager().updateVisual(managed);
        plugin.repository().savePlane(managed.plane(), false);
        plugin.planeManager().audit(managed, player.getName(), "ADMIN_REPAIR");
        plugin.messages().send(player, "admin-repaired");
    }

    private void navigation(CommandSender sender, String[] args) {
        Player player = player(sender); if (player == null) return;
        if (args.length == 2 && args[1].equalsIgnoreCase("off")) {
            PlaneManager.ManagedPlane managed = plugin.planeManager().targeted(player, 6);
            if (managed != null) plugin.navigation().off(managed);
            return;
        }
        if (args.length == 1) plugin.guiManager().open(player, new de.praxios.planes.gui.BeaconNavigationGui(plugin));
        else plugin.messages().send(player, "beacon-nav-usage");
    }

    private void book(CommandSender sender) {
        Player player = player(sender);
        if (player == null) return;
        plugin.items().give(player, plugin.items().createPilotBook());
        plugin.messages().send(player, "book-received");
    }

    private void reload(CommandSender sender) {
        if (!admin(sender)) return;
        plugin.reloadBetterPlanes();
        plugin.messages().send(sender, "reloaded");
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        plugin.messages().send(sender, "player-only"); return null;
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("praxios.planes.admin")) return true;
        plugin.messages().send(sender, "no-permission"); return false;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        ChatRenameSession session = plugin.guiManager().renameSessions().get(event.getPlayer().getUniqueId());
        if (session == null) return;
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        plugin.scheduler().runGlobal(() -> session.handle(event.getPlayer(), text));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) return filter(List.of("help", "recipes", "nav", "book", "control", "accept", "deny", "give", "part", "module", "wrench", "inspect", "repair", "reload"), args[0]);
        if (args.length == 2 && args[0].equalsIgnoreCase("nav")) return filter(List.of("off"), args[1]);
        if (args.length == 2 && List.of("give", "part", "module", "wrench", "inspect").contains(args[0].toLowerCase(Locale.ROOT))) return null;
        if (args.length == 2 && args[0].equalsIgnoreCase("control")) return filter(List.of("comfort", "pilot"), args[1]);
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) return filter(List.of(
                "kit_gyrocopter", "kit_scout_biplane", "kit_floatplane", "kit_cargo_twin",
                "gyrocopter", "scout_biplane", "floatplane", "cargo_twin",
                "propeller", "wing_set", "fuselage", "light_engine", "heavy_twin_engine",
                "module_extra_fuel_tank", "module_reinforced_propeller", "module_amphibious_floats",
                "module_emergency_parachute", "module_autopilot_stabilizer",
                "repair_wrench", "pilot_book", "help_book", "airfield_beacon"), args[2]);
        if (args.length == 3 && args[0].equalsIgnoreCase("part")) return filter(Arrays.stream(CraftPartType.values()).map(Enum::name).toList(), args[2]);
        if (args.length == 3 && args[0].equalsIgnoreCase("module")) return filter(Arrays.stream(UpgradeModule.values()).map(Enum::name).toList(), args[2]);
        if (args.length == 4 && args[0].equalsIgnoreCase("give")) return filter(Arrays.stream(WoodStyle.values()).map(Enum::name).toList(), args[3]);
        if (args.length == 5 && args[0].equalsIgnoreCase("give")) return filter(Arrays.stream(DyeColor.values()).map(Enum::name).toList(), args[4]);
        return List.of();
    }

    private static List<String> filter(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) if (value.toLowerCase(Locale.ROOT).startsWith(lower)) result.add(value);
        return result;
    }
}
