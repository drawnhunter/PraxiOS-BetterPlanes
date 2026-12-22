package de.praxios.planes.core.ui;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.scheduler.ScheduledTaskHandle;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.function.BiConsumer;

public final class ChatRenameSession {
    private final PraxiOSBetterPlanesPlugin plugin;
    private final UUID playerId;
    private final UUID planeId;
    private final BiConsumer<Player, String> completion;
    private final ScheduledTaskHandle timeout;
    private volatile boolean finished;

    public ChatRenameSession(PraxiOSBetterPlanesPlugin plugin, Player player, UUID planeId, BiConsumer<Player, String> completion) {
        this(plugin, player, planeId, plugin.messages().component("rename-started").clickEvent(ClickEvent.runCommand("/bp rename cancel")), completion);
    }

    public ChatRenameSession(PraxiOSBetterPlanesPlugin plugin, Player player, UUID planeId, net.kyori.adventure.text.Component prompt, BiConsumer<Player, String> completion) {
        this.plugin = plugin;
        this.playerId = player.getUniqueId();
        this.planeId = planeId;
        this.completion = completion;
        plugin.guiManager().renameSessions().put(playerId, this);
        player.closeInventory();
        player.sendMessage(prompt);
        timeout = plugin.scheduler().runGlobalLater(() -> {
            if (!finished) {
                finished = true;
                plugin.guiManager().renameSessions().remove(playerId, this);
                Player online = plugin.getServer().getPlayer(playerId);
                if (online != null) plugin.messages().send(online, "rename-timeout");
            }
        }, 30 * 20L);
    }

    public void handle(Player player, String input) {
        if (finished || !player.getUniqueId().equals(playerId)) return;
        if (input.equalsIgnoreCase("cancel")) { cancel(true); return; }
        finished = true;
        timeout.cancel();
        plugin.guiManager().renameSessions().remove(playerId, this);
        completion.accept(player, input);
    }

    public void cancel(boolean notify) {
        if (finished) return;
        finished = true;
        timeout.cancel();
        plugin.guiManager().renameSessions().remove(playerId, this);
        Player player = plugin.getServer().getPlayer(playerId);
        if (notify && player != null) plugin.messages().send(player, "rename-cancelled");
    }

    public UUID planeId() { return planeId; }
    public boolean isFor(UUID player) { return playerId.equals(player); }
}
