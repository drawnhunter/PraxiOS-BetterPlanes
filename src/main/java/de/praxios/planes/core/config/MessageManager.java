package de.praxios.planes.core.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class MessageManager {
    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private YamlConfiguration messages;
    private YamlConfiguration fallback;

    public MessageManager(JavaPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
        reload();
    }

    public void reload() {
        load("en");
        fallback = messages;
        load(config.language());
    }

    private void load(String language) {
        String name = "messages_" + ("en".equals(language) || "de".equals(language) ? language : "de") + ".yml";
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) plugin.saveResource(name, false);
        messages = YamlConfiguration.loadConfiguration(file);
        var resource = plugin.getResource(name);
        if (resource != null) {
            try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
                messages.setDefaults(YamlConfiguration.loadConfiguration(reader));
            } catch (Exception exception) {
                plugin.getLogger().warning("Could not load message defaults " + name + ": " + exception.getMessage());
            }
        }
    }

    public Component component(String key, Map<String, String> placeholders) {
        String value = messages.getString(key, fallback.getString(key, key));
        TagResolver[] tags = placeholders.entrySet().stream().map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())).toArray(TagResolver[]::new);
        return miniMessage.deserialize(value, tags);
    }

    public Component component(String key) { return component(key, Map.of()); }

    public Component prefixed(String key, Map<String, String> placeholders) {
        return component("prefix").append(component(key, placeholders));
    }

    public void send(CommandSender receiver, String key) { send(receiver, key, Map.of()); }

    public void send(CommandSender receiver, String key, Map<String, String> placeholders) {
        receiver.sendMessage(prefixed(key, placeholders));
    }

    public void actionbar(Player player, Component message) { player.sendActionBar(message); }

    public Component list(String key) {
        Component result = Component.empty();
        for (String line : messages.getStringList(key)) result = result.append(miniMessage.deserialize(line)).append(Component.newline());
        return result;
    }
}
