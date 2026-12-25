package de.praxios.planes.core.ui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public abstract class PraxiOSGui implements InventoryHolder {
    public enum GuiType { AVIATION_HUB, DASHBOARD, FLEET, CUSTOMIZATION, RECIPES, TRUST, TRANSFER, AUDIT, BEACON_CONFIG, BEACON_NAVIGATION }

    protected final Plugin plugin;
    private final GuiType type;
    private final UUID planeUuid;
    private final UUID sessionUuid;
    protected Inventory inventory;

    @SuppressWarnings("this-escape")
    protected PraxiOSGui(Plugin plugin, GuiType type, UUID planeUuid, Component title, int size) {
        this.plugin = plugin;
        this.type = type;
        this.planeUuid = planeUuid;
        this.sessionUuid = UUID.randomUUID();
        this.inventory = Bukkit.createInventory(this, size, title);
    }

    @Override public @NotNull Inventory getInventory() { return inventory; }
    public GuiType type() { return type; }
    public UUID planeUuid() { return planeUuid; }
    public UUID sessionUuid() { return sessionUuid; }

    public void open(Player player) { player.openInventory(inventory); }
    public void render(Player player) { }
    public void onClick(Player player, InventoryClickEvent event) { }
    public void onClose(Player player) { }

    protected void fill(Material material, Component name) {
        ItemStack filler = item(material, name, List.of());
        for (int i = 0; i < inventory.getSize(); i++) inventory.setItem(i, filler);
    }

    protected ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack item = ItemStack.of(material);
        item.editMeta(meta -> {
            meta.displayName(name);
            meta.lore(new ArrayList<>(lore));
        });
        return item;
    }

    protected void backAndClose(int back, int close) {
        inventory.setItem(back, item(Material.ARROW, Component.text("Back"), List.of()));
        inventory.setItem(close, item(Material.BARRIER, Component.text("Close"), List.of()));
    }

    protected static boolean right(ClickType click) { return click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT; }
}
