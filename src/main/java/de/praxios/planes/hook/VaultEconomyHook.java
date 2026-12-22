package de.praxios.planes.hook;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.Plugin;

public final class VaultEconomyHook {
    private final Economy economy;

    public VaultEconomyHook(Plugin plugin) {
        RegisteredServiceProvider<Economy> registration = plugin.getServer().getServicesManager().getRegistration(Economy.class);
        economy = registration == null ? null : registration.getProvider();
    }

    public boolean available() { return economy != null; }
    public boolean canAfford(Player player, double amount) { return amount >= 0 && (amount == 0 || economy != null && economy.has(player, amount)); }

    public boolean charge(Player player, double amount) {
        if (amount < 0 || economy == null || amount > 0 && !economy.has(player, amount)) return false;
        return amount == 0 || economy.withdrawPlayer(player, amount).transactionSuccess();
    }

    public boolean pay(Player player, double amount) {
        return amount == 0 || economy != null && economy.depositPlayer(player, amount).transactionSuccess();
    }

    public String format(double amount) { return economy == null ? String.format(java.util.Locale.ROOT, "%.2f", amount) : economy.format(amount); }
}
