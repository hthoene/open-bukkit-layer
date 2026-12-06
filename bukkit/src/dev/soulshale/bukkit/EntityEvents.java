// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsEvents;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.PortalType;
import org.bukkit.block.Block;
import org.bukkit.entity.AnimalTamer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.SheepDyeWoolEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.inventory.ItemStack;

import static dev.soulshale.bukkit.Events.uuid;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Native entity events → Bukkit events: picking up items, taming, breeding, portals,
 * transformations, death protection, dyeing sheep, projectiles launched and hitting, mounting
 * and leaving vehicles.
 */
final class EntityEvents {
    private EntityEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(EntityPickupItemEvent.class, SsEvents.event.ENTITY_PICKUP_ITEM);
        m.put(org.bukkit.event.player.PlayerAttemptPickupItemEvent.class, SsEvents.event.ENTITY_PICKUP_ITEM);
        m.put(legacyPickupClass(), SsEvents.event.ENTITY_PICKUP_ITEM);
        m.put(EntityTameEvent.class, SsEvents.event.ENTITY_TAME);
        m.put(EntityBreedEvent.class, SsEvents.event.ENTITY_BREED);
        m.put(EntityPortalEvent.class, SsEvents.event.ENTITY_PORTAL);
        m.put(PlayerPortalEvent.class, SsEvents.event.ENTITY_PORTAL);
        m.put(EntityTransformEvent.class, SsEvents.event.ENTITY_TRANSFORM);
        m.put(EntityResurrectEvent.class, SsEvents.event.ENTITY_RESURRECT);
        m.put(SheepDyeWoolEvent.class, SsEvents.event.SHEEP_DYE_WOOL);
        m.put(ProjectileLaunchEvent.class, SsEvents.event.PROJECTILE_LAUNCH);
        m.put(ProjectileHitEvent.class, SsEvents.event.PROJECTILE_HIT);
        m.put(VehicleEnterEvent.class, SsEvents.event.VEHICLE_ENTER);
        m.put(EntityMountEvent.class, SsEvents.event.VEHICLE_ENTER);
        m.put(VehicleExitEvent.class, SsEvents.event.VEHICLE_EXIT);
        m.put(EntityDismountEvent.class, SsEvents.event.VEHICLE_EXIT);
    }

    /** An entity of the event's world (the context's), a player wherever it is; null for none. */
    static Entity entity(MemorySegment e, long offset) {
        UUID id = uuid(e, offset);
        if (id.equals(WorldEvents.NIL)) {
            return null;
        }
        VPlayer p = Layer.server.players.get(id);
        if (p != null) {
            return p;
        }
        VWorld w = WorldEvents.contextWorld();
        return w == null ? null : WorldEvents.entity(w, id, null);
    }

    /**
     * The entity of a UUID field, its type from a key field: also one the world cannot be asked
     * about at the moment (an item while the server moves it).
     */
    static Entity entity(MemorySegment e, long offset, long kindOffset) {
        UUID id = uuid(e, offset);
        if (id.equals(WorldEvents.NIL)) {
            return null;
        }
        VPlayer p = Layer.server.players.get(id);
        if (p != null) {
            return p;
        }
        VWorld w = WorldEvents.contextWorld();
        return w == null ? null : WorldEvents.entity(w, id, Api.keyName(e.get(JAVA_INT, kindOffset)));
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.ENTITY_PICKUP_ITEM -> pickup(h.reinterpret(SsEvents.PickupEvent.SIZE));
            case SsEvents.event.ENTITY_TAME -> tame(h.reinterpret(SsEvents.TameEvent.SIZE));
            case SsEvents.event.ENTITY_BREED -> breed(h.reinterpret(SsEvents.BreedEvent.SIZE));
            case SsEvents.event.ENTITY_PORTAL -> portal(h.reinterpret(SsEvents.PortalEvent.SIZE));
            case SsEvents.event.ENTITY_TRANSFORM -> transform(h.reinterpret(SsEvents.TransformEvent.SIZE));
            case SsEvents.event.ENTITY_RESURRECT -> resurrect(h.reinterpret(SsEvents.EntityEvent.SIZE));
            case SsEvents.event.SHEEP_DYE_WOOL -> dye(h.reinterpret(SsEvents.SheepDyeEvent.SIZE));
            case SsEvents.event.PROJECTILE_LAUNCH -> launch(h.reinterpret(SsEvents.ProjectileLaunchEvent.SIZE));
            case SsEvents.event.PROJECTILE_HIT -> hit(h.reinterpret(SsEvents.ProjectileHitEvent.SIZE));
            case SsEvents.event.VEHICLE_ENTER, SsEvents.event.VEHICLE_EXIT -> vehicle(kind, h.reinterpret(SsEvents.VehicleEvent.SIZE));
            default -> null;
        };
    }

    private static Events.State pickup(MemorySegment e) {
        boolean attempt = Events.listens(org.bukkit.event.player.PlayerAttemptPickupItemEvent.class);
        @SuppressWarnings("deprecation")
        boolean legacy = Events.listens(org.bukkit.event.player.PlayerPickupItemEvent.class);
        if (!Events.listens(EntityPickupItemEvent.class) && !attempt && !legacy
                || !(entity(e, SsEvents.PickupEvent.entity) instanceof LivingEntity who)) {
            return null;
        }
        // the picker's world: a player's tick names no world of its own
        VWorld w = WorldEvents.contextWorld();
        if (w == null && who.getWorld() instanceof VWorld own) {
            w = own;
        }
        Entity picked = WorldEvents.entity(w, uuid(e, SsEvents.PickupEvent.item_entity), "minecraft:item");
        if (!(picked instanceof Item item)) {
            return null;
        }
        int count = e.get(JAVA_INT, SsEvents.PickupEvent.count);
        int remaining = Math.max(0, WorldEvents.stack(e, SsEvents.PickupEvent.item).getAmount() - count);
        // Paper: a player's attempt first, then the old player event and the entity event.
        List<Event> events = new ArrayList<>();
        if (who instanceof Player p) {
            if (attempt) {
                events.add(new org.bukkit.event.player.PlayerAttemptPickupItemEvent(p, item, remaining));
            }
            if (legacy) {
                events.add(legacyPickup(p, item, remaining));
            }
        }
        if (Events.listens(EntityPickupItemEvent.class)) {
            events.add(new EntityPickupItemEvent(who, item, remaining));
        }
        return events.isEmpty() ? null : new EventStates.Fire(e, events, null);
    }

    @SuppressWarnings("deprecation")
    private static Class<? extends Event> legacyPickupClass() {
        return org.bukkit.event.player.PlayerPickupItemEvent.class;
    }

    @SuppressWarnings("deprecation")
    private static Event legacyPickup(Player p, Item item, int remaining) {
        return new org.bukkit.event.player.PlayerPickupItemEvent(p, item, remaining);
    }

    private static Events.State tame(MemorySegment e) {
        if (!Events.listens(EntityTameEvent.class) || !(entity(e, SsEvents.TameEvent.entity) instanceof LivingEntity animal)
                || !(entity(e, SsEvents.TameEvent.owner) instanceof AnimalTamer owner)) {
            return null;
        }
        return EventStates.Fire.of(e, new EntityTameEvent(animal, owner));
    }

    private static Events.State breed(MemorySegment e) {
        if (!Events.listens(EntityBreedEvent.class) || !(entity(e, SsEvents.BreedEvent.child) instanceof LivingEntity child)
                || !(entity(e, SsEvents.BreedEvent.mother) instanceof LivingEntity mother)
                || !(entity(e, SsEvents.BreedEvent.father) instanceof LivingEntity father)) {
            return null;
        }
        LivingEntity breeder = entity(e, SsEvents.BreedEvent.breeder) instanceof LivingEntity l ? l : null;
        // The food the breeder used is gone by now: Paper reports the item in hand, which the
        // record does not carry.
        EntityBreedEvent event = new EntityBreedEvent(child, mother, father, breeder, null,
                e.get(JAVA_INT, SsEvents.BreedEvent.experience));
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SsEvents.BreedEvent.experience, event.getExperience()));
    }

    private static Events.State portal(MemorySegment e) {
        Entity who = entity(e, SsEvents.PortalEvent.entity);
        if (who == null) {
            return null;
        }
        Location from = Events.location(e, SsEvents.PortalEvent.from);
        Location to = Events.location(e, SsEvents.PortalEvent.to);
        int portal = e.get(JAVA_INT, SsEvents.PortalEvent.portal);
        EntityPortalEvent event;
        if (who instanceof Player p) {
            if (!Events.listens(PlayerPortalEvent.class)) {
                return null;
            }
            PlayerTeleportEvent.TeleportCause cause = switch (portal) {
                case SsEvents.portal_kind.END -> PlayerTeleportEvent.TeleportCause.END_PORTAL;
                case SsEvents.portal_kind.END_GATEWAY -> PlayerTeleportEvent.TeleportCause.END_GATEWAY;
                default -> PlayerTeleportEvent.TeleportCause.NETHER_PORTAL;
            };
            PlayerPortalEvent pe = new PlayerPortalEvent(p, from, to, cause);
            return EventStates.Fire.of(e, pe, () -> {
                if (pe.getTo() != null) {
                    Events.writeLocation(e, SsEvents.PortalEvent.to, pe.getTo());
                }
            });
        }
        if (!Events.listens(EntityPortalEvent.class)) {
            return null;
        }
        PortalType type = switch (portal) {
            case SsEvents.portal_kind.END -> PortalType.ENDER;
            case SsEvents.portal_kind.END_GATEWAY -> PortalType.END_GATEWAY;
            default -> PortalType.NETHER;
        };
        event = new EntityPortalEvent(who, from, to, 128, true, 16, type);
        EntityPortalEvent ev = event;
        return EventStates.Fire.of(e, ev, () -> {
            if (ev.getTo() != null) {
                Events.writeLocation(e, SsEvents.PortalEvent.to, ev.getTo());
            }
        });
    }

    private static Events.State transform(MemorySegment e) {
        Entity from = entity(e, SsEvents.TransformEvent.entity);
        Entity to = entity(e, SsEvents.TransformEvent.new_entity);
        if (from == null || to == null) {
            return null;
        }
        // Paper's zap events come first for a lightning conversion.
        Event zap = e.get(JAVA_INT, SsEvents.TransformEvent.reason) == SsEvents.transform_reason.LIGHTNING
                ? ActionEventsMore.zap(from, to) : null;
        if (!Events.listens(EntityTransformEvent.class)) {
            return zap == null ? null : EventStates.Fire.of(e, zap);
        }
        EntityTransformEvent.TransformReason reason = switch (e.get(JAVA_INT, SsEvents.TransformEvent.reason)) {
            case SsEvents.transform_reason.CURED -> EntityTransformEvent.TransformReason.CURED;
            case SsEvents.transform_reason.INFECTION -> EntityTransformEvent.TransformReason.INFECTION;
            case SsEvents.transform_reason.DROWNED -> EntityTransformEvent.TransformReason.DROWNED;
            case SsEvents.transform_reason.FROZEN -> EntityTransformEvent.TransformReason.FROZEN;
            case SsEvents.transform_reason.LIGHTNING -> EntityTransformEvent.TransformReason.LIGHTNING;
            case SsEvents.transform_reason.PIGLIN_ZOMBIFIED -> EntityTransformEvent.TransformReason.PIGLIN_ZOMBIFIED;
            case SsEvents.transform_reason.SHEARED -> EntityTransformEvent.TransformReason.SHEARED;
            case SsEvents.transform_reason.SPLIT -> EntityTransformEvent.TransformReason.SPLIT;
            case SsEvents.transform_reason.METAMORPHOSIS -> EntityTransformEvent.TransformReason.METAMORPHOSIS;
            default -> EntityTransformEvent.TransformReason.UNKNOWN;
        };
        List<Entity> all = new ArrayList<>(List.of(to));
        EntityTransformEvent transform = new EntityTransformEvent(from, all, reason);
        return zap == null ? EventStates.Fire.of(e, transform)
                : new EventStates.Fire(e, List.of(zap, transform), null);
    }

    private static Events.State resurrect(MemorySegment e) {
        if (!Events.listens(EntityResurrectEvent.class) || !(entity(e, SsEvents.EntityEvent.entity) instanceof LivingEntity who)) {
            return null;
        }
        return EventStates.Fire.of(e, new EntityResurrectEvent(who, totemHand(who)));
    }

    /** The hand holding the death protection item, main hand first as Vanilla checks. */
    private static org.bukkit.inventory.EquipmentSlot totemHand(LivingEntity who) {
        var eq = who.getEquipment();
        if (eq == null) {
            return null;
        }
        ItemStack main = eq.getItemInMainHand();
        if (main.hasData(io.papermc.paper.datacomponent.DataComponentTypes.DEATH_PROTECTION)) {
            return org.bukkit.inventory.EquipmentSlot.HAND;
        }
        return eq.getItemInOffHand().hasData(io.papermc.paper.datacomponent.DataComponentTypes.DEATH_PROTECTION)
                ? org.bukkit.inventory.EquipmentSlot.OFF_HAND : null;
    }

    private static Events.State dye(MemorySegment e) {
        if (!Events.listens(SheepDyeWoolEvent.class) || !(entity(e, SsEvents.SheepDyeEvent.entity) instanceof Sheep sheep)) {
            return null;
        }
        DyeColor color;
        try {
            color = DyeColor.valueOf(Events.str(e, SsEvents.SheepDyeEvent.color).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
        Player player = entity(e, SsEvents.SheepDyeEvent.player) instanceof Player p ? p : null;
        return EventStates.Fire.of(e, new SheepDyeWoolEvent(sheep, color, player));
    }

    private static Events.State launch(MemorySegment e) {
        boolean player = Events.listens(com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent.class);
        if (!Events.listens(ProjectileLaunchEvent.class) && !player) {
            return null;
        }
        Entity projectile = entity(e, SsEvents.ProjectileLaunchEvent.projectile);
        if (projectile == null) {
            return null;
        }
        // Paper: the player's launch of the projectile it made, then its launch into the world.
        List<Event> events = new ArrayList<>();
        Event launch = player ? PaperEvents.launched(projectile, entity(e, SsEvents.ProjectileLaunchEvent.shooter)) : null;
        if (launch != null) {
            events.add(launch);
        }
        if (Events.listens(ProjectileLaunchEvent.class)) {
            events.add(new ProjectileLaunchEvent(projectile));
        }
        return events.isEmpty() ? null : new EventStates.Fire(e, events, null);
    }

    private static Events.State hit(MemorySegment e) {
        if (!Events.listens(ProjectileHitEvent.class)
                || !(entity(e, SsEvents.ProjectileHitEvent.projectile) instanceof Projectile projectile)) {
            return null;
        }
        Entity target = entity(e, SsEvents.ProjectileHitEvent.entity);
        Block block = null;
        org.bukkit.block.BlockFace face = null;
        if (target == null && projectile.getWorld() instanceof VWorld w) {
            block = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.ProjectileHitEvent.pos));
            face = WorldEvents.face(e.get(JAVA_INT, SsEvents.ProjectileHitEvent.face));
        }
        return EventStates.Fire.of(e, new ProjectileHitEvent(projectile, target, block, face));
    }

    private static Events.State vehicle(int kind, MemorySegment e) {
        boolean enter = kind == SsEvents.event.VEHICLE_ENTER;
        boolean mount = Events.listens(enter ? EntityMountEvent.class : EntityDismountEvent.class);
        boolean vehicleEvent = Events.listens(enter ? VehicleEnterEvent.class : VehicleExitEvent.class);
        if (!mount && !vehicleEvent) {
            return null;
        }
        Entity passenger = entity(e, SsEvents.VehicleEvent.passenger);
        Entity vehicle = entity(e, SsEvents.VehicleEvent.vehicle);
        if (passenger == null || vehicle == null) {
            return null;
        }
        List<Event> events = new ArrayList<>();
        if (vehicleEvent && vehicle instanceof Vehicle v) {
            if (enter) {
                events.add(new VehicleEnterEvent(v, passenger));
            } else if (passenger instanceof LivingEntity l) {
                events.add(new VehicleExitEvent(v, l));
            }
        }
        if (mount) {
            events.add(enter ? new EntityMountEvent(passenger, vehicle) : new EntityDismountEvent(passenger, vehicle));
        }
        // Paper fires the mount event only for an entering or leaving the vehicle event let through.
        return events.isEmpty() ? null : new EventStates.Fire(e, events, null).chain();
    }
}
