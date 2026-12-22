package de.praxios.planes.hook;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class PlanesPlaceholderExpansion extends PlaceholderExpansion {
    private final PraxiOSBetterPlanesPlugin plugin;

    public PlanesPlaceholderExpansion(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }
    @Override public @NotNull String getIdentifier() { return "praxios_planes"; }
    @Override public @NotNull String getAuthor() { return "PraxiOS"; }
    @Override public @NotNull String getVersion() { return plugin.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public @Nullable String onPlaceholderRequest(Player player, @NotNull String params) {
        if (player == null) return "";
        return switch (params.toLowerCase(java.util.Locale.ROOT)) {
            case "count" -> Integer.toString(plugin.repository().cachedCount(player.getUniqueId()));
            case "limit" -> {
                int limit = plugin.planeManager().planeLimit(player);
                yield limit < 0 ? "unlimited" : Integer.toString(limit);
            }
            case "current" -> plugin.planeManager().currentPlaneName(player.getUniqueId());
            default -> null;
        };
    }
}
