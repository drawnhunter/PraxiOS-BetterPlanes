package de.praxios.planes.render;

import de.praxios.planes.core.scheduler.FoliaScheduler;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.model.UpgradeModule;
import de.praxios.planes.storage.PlanePdcKeys;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public final class PlaneDisplayRig {
    private final PlanePdcKeys keys;
    private final ItemDisplay root;
    private final java.util.function.ToIntFunction<de.praxios.planes.model.PlaneClass> customModelResolver;
    private final Map<String, BlockDisplay> parts = new LinkedHashMap<>();
    private final Map<String, Transformation> appliedTransformations = new LinkedHashMap<>();
    private final Map<Integer, ItemDisplay> seats = new LinkedHashMap<>();
    private final List<ItemDisplay> modelOverrides = new ArrayList<>();
    private Interaction hitbox;
    private TextDisplay nametag;

    private PlaneDisplayRig(PlanePdcKeys keys, ItemDisplay root, java.util.function.ToIntFunction<de.praxios.planes.model.PlaneClass> customModelResolver) {
        this.keys = keys;
        this.root = root;
        this.customModelResolver = customModelResolver;
    }

    public static PlaneDisplayRig create(PlaneInstance plane, Location location, PlanePdcKeys keys, java.util.function.ToIntFunction<de.praxios.planes.model.PlaneClass> customModelResolver) {
        ItemDisplay root = location.getWorld().spawn(location, ItemDisplay.class, display -> {
            display.setItemStack(null);
            display.setInvulnerable(true);
            display.setPersistent(true);
            display.setGravity(false);
            display.setTeleportDuration(2);
            display.setBillboard(Display.Billboard.FIXED);
            display.setRotation(0,0);
        });
        PlaneDisplayRig rig = new PlaneDisplayRig(keys, root, customModelResolver);
        rig.ensureComplete(plane);
        rig.apply(plane);
        return rig;
    }

    public static PlaneDisplayRig adopt(ItemDisplay root, PlanePdcKeys keys, java.util.function.ToIntFunction<de.praxios.planes.model.PlaneClass> customModelResolver) {
        root.setRotation(0,0);
        return new PlaneDisplayRig(keys, root, customModelResolver);
    }

    public boolean adoptChild(Entity entity, PlaneInstance plane) {
        var pdc = entity.getPersistentDataContainer();
        String parent = pdc.get(keys.parentPlaneUuid, PersistentDataType.STRING);
        String partId = pdc.get(keys.partId, PersistentDataType.STRING);
        if (!plane.planeUuid().toString().equals(parent) || partId == null) return false;
        if (entity instanceof Interaction interaction && partId.equals("hitbox")) {
            if (hitbox != null && hitbox.getUniqueId() != entity.getUniqueId()) throw new IllegalStateException("Duplicate hitbox for " + plane.planeUuid());
            hitbox = interaction;
            return true;
        }
        if (entity instanceof TextDisplay text && partId.equals("nametag")) {
            if (nametag != null && nametag.getUniqueId() != entity.getUniqueId()) throw new IllegalStateException("Duplicate nametag for " + plane.planeUuid());
            nametag = text;
            if (text.getVehicle() == root) root.removePassenger(text);
            text.teleportAsync(root.getLocation().clone().add(0,1.85,0));
            return true;
        }
        if (entity instanceof ItemDisplay seat && partId.startsWith("seat_")) {
            int index = pdc.getOrDefault(keys.seatIndex, PersistentDataType.INTEGER, -1);
            if (index < 0 || index >= PlaneBlueprints.get(plane.planeClass()).seats().size()) throw new IllegalStateException("Invalid seat index " + index);
            ItemDisplay previous = seats.putIfAbsent(index, seat);
            if (previous != null && previous.getUniqueId() != entity.getUniqueId()) throw new IllegalStateException("Duplicate seat " + index + " for " + plane.planeUuid());
            return true;
        }
        if (entity instanceof BlockDisplay block) {
            BlockDisplay previous = parts.putIfAbsent(partId, block);
            if (previous != null && previous.getUniqueId() != entity.getUniqueId()) throw new IllegalStateException("Duplicate part " + partId + " for " + plane.planeUuid());
            return true;
        }
        if (entity instanceof ItemDisplay model && partId.equals("model_override")) {
            if (!modelOverrides.contains(model)) modelOverrides.add(model);
            return true;
        }
        return false;
    }

    public void ensureComplete(PlaneInstance plane) {
        var blueprint = PlaneBlueprints.get(plane.planeClass());
        if (planeClassCustomModel(plane) <= 0) {
            for (BlueprintPart blueprintPart : blueprint.parts()) {
                if (!parts.containsKey(blueprintPart.id())) parts.put(blueprintPart.id(), spawnPart(blueprintPart));
            }
        } else if (modelOverrides.isEmpty()) {
            ItemDisplay model = root.getWorld().spawn(root.getLocation(), ItemDisplay.class, display -> {
                ItemStack item = ItemStack.of(Material.PAPER);
                int modelData = planeClassCustomModel(plane);
                item.editMeta(meta -> {
                    var component = meta.getCustomModelDataComponent();
                    component.setFloats(List.of((float) modelData));
                    meta.setCustomModelDataComponent(component);
                });
                display.setItemStack(item);
                configureChild(display, plane, "model_override", PlanePdcKeys.EntityRole.PART);
                display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1,1,1), new Quaternionf()));
                root.addPassenger(display);
            });
            modelOverrides.add(model);
        }
        for (int i = 0; i < blueprint.seats().size(); i++) {
            int index = i;
            seats.computeIfAbsent(i, ignored -> root.getWorld().spawn(seatLocation(root.getLocation(), plane, blueprint.seats().get(index)), ItemDisplay.class, seat -> {
                seat.setItemStack(null);
                seat.setInvulnerable(true);
                seat.setPersistent(true);
                seat.setGravity(false);
                seat.setTeleportDuration(2);
                seat.setBillboard(Display.Billboard.FIXED);
                configureChild(seat, plane, "seat_" + index, PlanePdcKeys.EntityRole.SEAT);
                seat.getPersistentDataContainer().set(keys.seatIndex, PersistentDataType.INTEGER, index);
            }));
        }
        if (hitbox == null) hitbox = root.getWorld().spawn(root.getLocation(), Interaction.class, interaction -> {
            float width = plane.planeClass() == de.praxios.planes.model.PlaneClass.CARGO_TWIN ? 3.4f : 2.4f;
            float height = plane.planeClass() == de.praxios.planes.model.PlaneClass.CARGO_TWIN ? 2.2f : 1.8f;
            interaction.setInteractionWidth(width);
            interaction.setInteractionHeight(height);
            interaction.setResponsive(true);
            interaction.setInvulnerable(true);
            interaction.setPersistent(true);
            configureChild(interaction, plane, "hitbox", PlanePdcKeys.EntityRole.HITBOX);
            root.addPassenger(interaction);
        });
        if (nametag == null) nametag = root.getWorld().spawn(root.getLocation().clone().add(0,1.85,0), TextDisplay.class, text -> {
            text.setPersistent(true);
            text.setInvulnerable(true);
            text.setGravity(false);
            text.setSeeThrough(false);
            text.setBillboard(Display.Billboard.CENTER);
            configureChild(text, plane, "nametag", PlanePdcKeys.EntityRole.PART);
        });
    }

    private int planeClassCustomModel(PlaneInstance plane) {
        return customModelResolver.applyAsInt(plane.planeClass());
    }

    private BlockDisplay spawnPart(BlueprintPart blueprintPart) {
        return root.getWorld().spawn(root.getLocation(), BlockDisplay.class, display -> {
            display.setInvulnerable(true);
            display.setPersistent(true);
            display.setGravity(false);
            display.setInterpolationDuration(1);
            display.setInterpolationDelay(0);
            display.setBillboard(Display.Billboard.FIXED);
            display.setRotation(0, 0);
            display.setBlock(Material.STONE.createBlockData());
            root.addPassenger(display);
        });
    }

    public void apply(PlaneInstance plane) {
        if (root.getYaw() != 0 || root.getPitch() != 0) root.setRotation(0, 0);
        for (BlueprintPart blueprintPart : PlaneBlueprints.get(plane.planeClass()).parts()) {
            BlockDisplay part = parts.get(blueprintPart.id());
            if (part == null) continue;
            var pdc = part.getPersistentDataContainer();
            pdc.set(keys.parentPlaneUuid, PersistentDataType.STRING, plane.planeUuid().toString());
            pdc.set(keys.partId, PersistentDataType.STRING, blueprintPart.id());
            pdc.set(keys.entityRole, PersistentDataType.STRING, PlanePdcKeys.EntityRole.PART.name());
            if (part.getYaw() != 0 || part.getPitch() != 0) part.setRotation(0, 0);
            BlockData block = material(plane, blueprintPart.role()).createBlockData();
            if (!part.getBlock().equals(block)) part.setBlock(block);
            Display.Brightness brightness = blueprintPart.role() == PartRole.LAMP && plane.headlightOn() ? new Display.Brightness(15,15) : null;
            if (!java.util.Objects.equals(part.getBrightness(), brightness)) part.setBrightness(brightness);
            Quaternionf planeQ = orientation(plane.yaw(), plane.pitch(), plane.roll());
            Quaternionf partQ = new Quaternionf().rotateXYZ(rad(blueprintPart.eulerDeg().x), rad(blueprintPart.eulerDeg().y), rad(blueprintPart.eulerDeg().z));
            if (blueprintPart.role() == PartRole.PROPELLER) partQ.rotateZ(plane.propellerAngle());
            if (blueprintPart.role() == PartRole.ROTOR) partQ.rotateY(plane.propellerAngle());
            Quaternionf finalQ = new Quaternionf(planeQ).mul(partQ);
            Vector3f scale = blueprintPart.scale();
            Vector3f center = new Vector3f(-scale.x * .5f, -scale.y * .5f, -scale.z * .5f);
            partQ.transform(center);
            Vector3f translation = new Vector3f(blueprintPart.offset()).add(center);
            planeQ.transform(translation);
            Transformation next = new Transformation(translation, finalQ, scale, new Quaternionf());
            if (!sameTransformation(appliedTransformations.get(blueprintPart.id()), next)) {
                part.setInterpolationDelay(0);
                part.setInterpolationDuration(1);
                part.setTransformation(next);
                appliedTransformations.put(blueprintPart.id(), next);
            }
        }
        updateNametag(plane, plane.nametagMode() != de.praxios.planes.model.NametagMode.HOVER_ONLY);
    }

    private static boolean sameTransformation(Transformation previous, Transformation next) {
        return previous != null && previous.getTranslation().equals(next.getTranslation())
                && previous.getLeftRotation().equals(next.getLeftRotation())
                && previous.getScale().equals(next.getScale())
                && previous.getRightRotation().equals(next.getRightRotation());
    }

    private static Material material(PlaneInstance plane, PartRole role) {
        return switch (role) {
            case PRIMARY_WOOD -> plane.woodStyle().planks();
            case WOOD_SLAB -> plane.woodStyle().slab();
            case WING_COLOR -> Material.valueOf(plane.wingDye().name() + "_CONCRETE");
            case ENGINE -> switch (plane.planeClass()) {
                case GYROCOPTER, SCOUT_BIPLANE -> Material.COPPER_BLOCK;
                case FLOATPLANE, CARGO_TWIN -> Material.IRON_BLOCK;
            };
            case PROPELLER, ROTOR -> Material.DARK_OAK_PLANKS;
            case GLASS -> Material.TINTED_GLASS;
            case SKID_FLOAT -> plane.planeClass() == de.praxios.planes.model.PlaneClass.FLOATPLANE || plane.hasModule(UpgradeModule.AMPHIBIOUS_FLOATS)
                    ? Material.WAXED_WEATHERED_COPPER : Material.BLACK_CONCRETE;
            case LAMP -> plane.headlightOn() ? Material.OCHRE_FROGLIGHT : Material.REDSTONE_LAMP;
        };
    }

    public void teleport(Location target, PlaneInstance plane, FoliaScheduler scheduler, Runnable complete) {
        Location rootTarget = target.clone();
        rootTarget.setYaw(0);
        rootTarget.setPitch(0);
        var movement = sameLocation(root.getLocation(), rootTarget)
                ? java.util.concurrent.CompletableFuture.completedFuture(true) : root.teleportAsync(rootTarget);
        movement.thenAccept(success -> scheduler.runEntity(root, () -> {
            if (!success || !root.isValid()) { complete.run(); return; }
            List<Entity> followers = new ArrayList<>(seats.values().stream().filter(Entity::isValid).toList());
            if (nametag != null && nametag.isValid()) followers.add(nametag);
            if (followers.isEmpty()) { complete.run(); return; }
            AtomicInteger remaining = new AtomicInteger(followers.size());
            for (Entity follower : followers) {
                Location followerTarget;
                if (follower == nametag) {
                    followerTarget = target.clone().add(0,1.85,0);
                    followerTarget.setYaw(0);
                    followerTarget.setPitch(0);
                } else {
                    int index = follower.getPersistentDataContainer().getOrDefault(keys.seatIndex, PersistentDataType.INTEGER, 0);
                    followerTarget = seatLocation(target, plane, PlaneBlueprints.get(plane.planeClass()).seats().get(index));
                }
                if (sameLocation(follower.getLocation(), followerTarget)) {
                    if (remaining.decrementAndGet() == 0) scheduler.runEntity(root, complete, () -> { });
                    continue;
                }
                follower.teleportAsync(followerTarget).whenComplete((ignored, error) -> {
                    if (remaining.decrementAndGet() == 0) scheduler.runEntity(root, complete, () -> { });
                });
            }
        }, complete));
    }

    private static boolean sameLocation(Location current, Location target) {
        return current.getWorld() == target.getWorld() && current.distanceSquared(target) < 1.0E-8
                && Math.abs(current.getYaw() - target.getYaw()) < .001 && Math.abs(current.getPitch() - target.getPitch()) < .001;
    }

    private static Location seatLocation(Location rootLocation, PlaneInstance plane, Vector3f offset) {
        Vector3f transformed = new Vector3f(offset);
        orientation(plane.yaw(), 0, 0).transform(transformed);
        Location result = rootLocation.clone().add(transformed.x, transformed.y, transformed.z);
        result.setYaw(plane.yaw());
        result.setPitch(0);
        return result;
    }

    private static Quaternionf orientation(float yaw, float pitch, float roll) {
        return new Quaternionf().rotateY(rad(-yaw)).rotateX(rad(pitch)).rotateZ(rad(roll));
    }

    private static float rad(float degrees) { return (float) Math.toRadians(degrees); }

    public void updateNametag(PlaneInstance plane, boolean hovering) {
        if (nametag == null) return;
        Component displayName = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(plane.customName());
        Component text = switch (plane.nametagMode()) {
            case ALWAYS_VISIBLE -> displayName;
            case HOVER_ONLY -> hovering ? displayName : Component.empty();
            case INFO_TAG -> displayName.append(Component.text(" ♥ " + percent(plane.hullHealth(), plane.maxHullHealth()) + "% | ⛽ " + percent(plane.fuelUnits(), plane.maxFuelUnits()) + "%"));
        };
        nametag.text(text);
    }

    private static int percent(double value, double max) { return max <= 0 ? 0 : (int) Math.round(value / max * 100); }

    private void configureChild(Entity entity, PlaneInstance plane, String partId, PlanePdcKeys.EntityRole role) {
        entity.getPersistentDataContainer().set(keys.parentPlaneUuid, PersistentDataType.STRING, plane.planeUuid().toString());
        entity.getPersistentDataContainer().set(keys.partId, PersistentDataType.STRING, partId);
        entity.getPersistentDataContainer().set(keys.entityRole, PersistentDataType.STRING, role.name());
    }

    public void remove() {
        for (Entity entity : allChildren()) if (entity.isValid()) entity.remove();
        if (root.isValid()) root.remove();
    }

    public Collection<Entity> allChildren() {
        List<Entity> entities = new ArrayList<>();
        entities.addAll(parts.values()); entities.addAll(seats.values()); entities.addAll(modelOverrides);
        if (hitbox != null) entities.add(hitbox);
        if (nametag != null) entities.add(nametag);
        return entities;
    }

    public ItemDisplay root() { return root; }
    public Map<Integer, ItemDisplay> seats() { return seats; }
    public Map<String, BlockDisplay> parts() { return parts; }
    public Interaction hitbox() { return hitbox; }
    public TextDisplay nametag() { return nametag; }
}
