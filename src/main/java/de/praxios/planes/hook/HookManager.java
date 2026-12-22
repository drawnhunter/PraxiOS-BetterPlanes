package de.praxios.planes.hook;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;

public final class HookManager {
    private final ClaimProtectionHook claims;
    private final CannabisCraftFuelHook cannabis;
    private final VaultEconomyHook vault;
    private final PlanesPlaceholderExpansion placeholders;

    public HookManager(PraxiOSBetterPlanesPlugin plugin) {
        claims = new ClaimProtectionHook(plugin);
        cannabis = new CannabisCraftFuelHook(plugin);
        vault = plugin.getServer().getPluginManager().isPluginEnabled("Vault") ? new VaultEconomyHook(plugin) : null;
        if (plugin.getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            placeholders = new PlanesPlaceholderExpansion(plugin);
            placeholders.register();
        } else placeholders = null;
    }

    public ClaimProtectionHook claims() { return claims; }
    public CannabisCraftFuelHook cannabis() { return cannabis; }
    public VaultEconomyHook vault() { return vault; }
    public PlanesPlaceholderExpansion placeholders() { return placeholders; }
}
