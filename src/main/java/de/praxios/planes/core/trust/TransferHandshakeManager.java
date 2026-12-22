package de.praxios.planes.core.trust;

import de.praxios.planes.PraxiOSBetterPlanesPlugin;
import de.praxios.planes.core.scheduler.ScheduledTaskHandle;
import de.praxios.planes.hook.VaultEconomyHook;
import de.praxios.planes.physics.PlaneManager;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TransferHandshakeManager {
    private record Offer(UUID plane, UUID owner, UUID recipient, double price, long createdAt,
                         Location ownerLocation, Location recipientLocation, ScheduledTaskHandle timeout) { }

    private final PraxiOSBetterPlanesPlugin plugin;
    private final Map<UUID, Offer> byRecipient = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> byPlane = new ConcurrentHashMap<>();

    public TransferHandshakeManager(PraxiOSBetterPlanesPlugin plugin) { this.plugin = plugin; }

    public boolean hasIncoming(UUID player) {
        Offer offer = byRecipient.get(player);
        return offer != null && System.currentTimeMillis() - offer.createdAt() <= 30_000;
    }

    public boolean offer(Player owner, Player recipient, PlaneManager.ManagedPlane managed, double price) {
        if (price < 0 || price > 0 && plugin.hooks().vault() == null) { plugin.messages().send(owner, "transfer-price"); return false; }
        if (!plugin.planeManager().isOwner(owner, managed) && !plugin.planeManager().isAdmin(owner) || !initiallyValid(owner, recipient, managed)) return false;
        cancelForPlane(managed.plane().planeUuid(), false);
        Offer existing = byRecipient.get(recipient.getUniqueId());
        if (existing != null) remove(existing);
        long now = System.currentTimeMillis();
        UUID plane = managed.plane().planeUuid();
        ScheduledTaskHandle timeout = plugin.scheduler().runGlobalLater(() -> {
            Offer current = byRecipient.get(recipient.getUniqueId());
            if (current != null && current.plane().equals(plane)) {
                remove(current);
                plugin.messages().send(owner, "transfer-cancelled");
                plugin.messages().send(recipient, "transfer-cancelled");
            }
        }, 30 * 20L);
        Offer offer = new Offer(plane, owner.getUniqueId(), recipient.getUniqueId(), price, now,
                owner.getLocation(), recipient.getLocation(), timeout);
        byRecipient.put(recipient.getUniqueId(), offer);
        byPlane.put(plane, recipient.getUniqueId());
        String formatted = price == 0 ? "0" : plugin.hooks().vault().format(price);
        plugin.messages().send(owner, "transfer-offered", Map.of("player", recipient.getName(), "price", formatted));
        plugin.messages().send(recipient, "transfer-received", Map.of("player", owner.getName(), "plane", managed.plane().customName(), "price", formatted));
        return true;
    }

    public void accept(Player recipient) {
        Offer offer = byRecipient.get(recipient.getUniqueId());
        if (offer == null) { plugin.messages().send(recipient, "transfer-none"); return; }
        remove(offer);
        if (!validate(offer)) { plugin.messages().send(recipient, "transfer-invalid"); return; }
        Player owner = plugin.getServer().getPlayer(offer.owner());
        PlaneManager.ManagedPlane managed = plugin.planeManager().byPlane(offer.plane());
        int limit = plugin.planeManager().planeLimit(recipient);
        plugin.repository().countPlanes(recipient.getUniqueId()).thenAccept(count -> plugin.scheduler().runGlobal(() -> {
            if (limit >= 0 && count >= limit || !validate(offer)) { plugin.messages().send(recipient, "transfer-invalid"); return; }
            VaultEconomyHook vault = plugin.hooks().vault();
            if (offer.price() > 0 && (vault == null || !vault.canAfford(recipient, offer.price()))) { plugin.messages().send(recipient, "transfer-price"); return; }
            if (offer.price() > 0 && !vault.charge(recipient, offer.price())) { plugin.messages().send(recipient, "transfer-price"); return; }
            if (offer.price() > 0 && !vault.pay(owner, offer.price())) {
                vault.pay(recipient, offer.price());
                plugin.messages().send(recipient, "transfer-invalid"); return;
            }
            Location root = managed.rig().root().getLocation();
            plugin.repository().transferOwnership(offer.plane(), recipient.getUniqueId(), recipient.getName(), root.getWorld().getName(), root.getX(), root.getY(), root.getZ())
                    .thenAccept(updated -> plugin.scheduler().runGlobal(() -> {
                        if (!updated) {
                            compensate(recipient, owner, offer.price());
                            plugin.messages().send(recipient, "transfer-invalid"); return;
                        }
                        managed.plane().ownerUuid(recipient.getUniqueId());
                        managed.plane().ownerName(recipient.getName());
                        managed.trust().clear();
                        plugin.planeManager().updateVisual(managed);
                        plugin.planeManager().audit(managed, recipient.getName(), "OWNERSHIP_FROM_" + owner.getName());
                        plugin.messages().send(recipient, "transfer-completed");
                        plugin.messages().send(owner, "transfer-completed");
                    })).exceptionally(error -> {
                        compensate(recipient, owner, offer.price());
                        plugin.getLogger().severe("Ownership transfer failed; payment was compensated: " + error.getMessage());
                        return null;
                    });
        })).exceptionally(error -> {
            plugin.getLogger().severe("Ownership transfer precheck failed: " + error.getMessage());
            return null;
        });
    }

    private void compensate(Player recipient, Player owner, double price) {
        VaultEconomyHook vault = plugin.hooks().vault();
        if (price <= 0 || vault == null) return;
        vault.pay(recipient, price);
        vault.charge(owner, price);
    }

    private boolean initiallyValid(Player owner, Player recipient, PlaneManager.ManagedPlane managed) {
        if (!recipient.isOnline() || owner.getUniqueId().equals(recipient.getUniqueId()) || managed.conflict()) return false;
        Location first = owner.getLocation();
        Location second = recipient.getLocation();
        if (first.getWorld() != second.getWorld()) return false;
        return first.distanceSquared(second) <= 15 * 15;
    }

    private boolean validate(Offer offer) {
        if (System.currentTimeMillis() - offer.createdAt() > 30_000) return false;
        Player owner = plugin.getServer().getPlayer(offer.owner());
        Player recipient = plugin.getServer().getPlayer(offer.recipient());
        PlaneManager.ManagedPlane managed = plugin.planeManager().byPlane(offer.plane());
        if (owner == null || recipient == null || managed == null || !owner.isOnline() || !recipient.isOnline()) return false;
        if (!samePosition(owner.getLocation(), offer.ownerLocation()) || !samePosition(recipient.getLocation(), offer.recipientLocation())) return false;
        if (!initiallyValid(owner, recipient, managed) || !plugin.planeManager().isOwner(owner, managed) && !plugin.planeManager().isAdmin(owner)) return false;
        return !managed.plane().disassembling() && !managed.plane().engineRunning();
    }

    private static boolean samePosition(Location first, Location second) {
        return first.getWorld() == second.getWorld() && first.getX() == second.getX() && first.getY() == second.getY() && first.getZ() == second.getZ();
    }

    public void deny(Player recipient) {
        Offer offer = byRecipient.get(recipient.getUniqueId());
        if (offer == null) { plugin.messages().send(recipient, "transfer-none"); return; }
        remove(offer);
        plugin.messages().send(recipient, "transfer-cancelled");
        Player owner = plugin.getServer().getPlayer(offer.owner());
        if (owner != null) plugin.messages().send(owner, "transfer-cancelled");
    }

    public void cancelPlayer(UUID player) {
        for (Offer offer : byRecipient.values().toArray(Offer[]::new)) if (offer.owner().equals(player) || offer.recipient().equals(player)) remove(offer);
    }

    public void cancelForPlane(UUID plane, boolean notify) {
        UUID recipient = byPlane.get(plane);
        Offer offer = recipient == null ? null : byRecipient.get(recipient);
        if (offer != null) {
            remove(offer);
            if (notify) {
                Player owner = plugin.getServer().getPlayer(offer.owner());
                Player target = plugin.getServer().getPlayer(offer.recipient());
                if (owner != null) plugin.messages().send(owner, "transfer-cancelled");
                if (target != null) plugin.messages().send(target, "transfer-cancelled");
            }
        }
    }

    private void remove(Offer offer) {
        offer.timeout().cancel();
        byRecipient.remove(offer.recipient(), offer);
        byPlane.remove(offer.plane(), offer.recipient());
    }

    public void shutdown() {
        for (Offer offer : byRecipient.values().toArray(Offer[]::new)) remove(offer);
    }
}
