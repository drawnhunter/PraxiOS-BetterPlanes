package de.praxios.planes.core.bridge;

import de.praxios.planes.core.ui.PraxiOSGui;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;

public final class PraxiOSServiceBridge {
    public record ServiceTab(String id, String display, Material icon, int order, Consumer<Player> opener, boolean own) { }

    private final Plugin plugin;
    private Properties ownProperties;

    public PraxiOSServiceBridge(Plugin plugin) {
        this.plugin = plugin;
    }

    public void register(Consumer<Player> opener) {
        Properties properties = new Properties();
        properties.setProperty("praxios.bridge", "1.0");
        properties.setProperty("module.id", "planes");
        properties.setProperty("module.display", "<gold>✈ Better Planes");
        properties.setProperty("module.icon", "ELYTRA");
        properties.setProperty("module.order", "40");
        properties.put("module.opener", opener);
        plugin.getServer().getServicesManager().register(Properties.class, properties, plugin, ServicePriority.Normal);
        ownProperties = properties;
    }

    public void unregister() {
        if (ownProperties != null) plugin.getServer().getServicesManager().unregister(Properties.class, ownProperties);
        ownProperties = null;
    }

    public List<ServiceTab> tabs() {
        List<ServiceTab> result = new ArrayList<>();
        for (RegisteredServiceProvider<Properties> registration : plugin.getServer().getServicesManager().getRegistrations(Properties.class)) {
            Properties properties = registration.getProvider();
            if (!"1.0".equals(properties.getProperty("praxios.bridge"))) continue;
            String id = properties.getProperty("module.id");
            String display = properties.getProperty("module.display");
            Object opener = properties.get("module.opener");
            Material icon = Material.matchMaterial(properties.getProperty("module.icon", ""));
            int order;
            try { order = Integer.parseInt(properties.getProperty("module.order")); }
            catch (RuntimeException exception) { continue; }
            if (id == null || id.isBlank() || display == null || icon == null || !(opener instanceof Consumer<?>)) continue;
            @SuppressWarnings("unchecked") Consumer<Player> playerOpener = (Consumer<Player>) opener;
            result.add(new ServiceTab(id, display, icon, order, playerOpener, properties == ownProperties));
        }
        result.sort(Comparator.comparingInt(ServiceTab::order).thenComparing(ServiceTab::id));
        return result;
    }
}
