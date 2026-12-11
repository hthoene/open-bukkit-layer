// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.Event;
import org.bukkit.event.vehicle.VehicleBlockCollisionEvent;
import org.bukkit.event.vehicle.VehicleCollisionEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.event.vehicle.VehicleUpdateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulEvents;

/**
 * Native vehicle events → Bukkit events: boats and minecarts placed, damaged, destroyed, moving,
 * ticking and colliding with blocks and entities. Moves and ticks come every tick: nothing is
 * built unless a listener exists.
 */
final class VehicleEvents {
    private VehicleEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(VehicleCreateEvent.class, SoulEvents.event.VEHICLE_CREATE);
        m.put(VehicleDamageEvent.class, SoulEvents.event.VEHICLE_DAMAGE);
        m.put(VehicleDestroyEvent.class, SoulEvents.event.VEHICLE_DESTROY);
        m.put(VehicleMoveEvent.class, SoulEvents.event.VEHICLE_MOVE);
        m.put(VehicleUpdateEvent.class, SoulEvents.event.VEHICLE_UPDATE);
        m.put(VehicleBlockCollisionEvent.class, SoulEvents.event.VEHICLE_BLOCK_COLLISION);
        m.put(VehicleEntityCollisionEvent.class, SoulEvents.event.VEHICLE_ENTITY_COLLISION);
        // Its handler list is the two collision events' (EventStates.implied adds the block one).
        m.put(VehicleCollisionEvent.class, SoulEvents.event.VEHICLE_ENTITY_COLLISION);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SoulEvents.event.VEHICLE_CREATE -> created(h.reinterpret(SoulEvents.VehicleEvent.SIZE));
            case SoulEvents.event.VEHICLE_DAMAGE, SoulEvents.event.VEHICLE_DESTROY ->
                damage(kind, h.reinterpret(SoulEvents.VehicleDamageEvent.SIZE));
            case SoulEvents.event.VEHICLE_MOVE -> move(h.reinterpret(SoulEvents.VehicleMoveEvent.SIZE));
            case SoulEvents.event.VEHICLE_UPDATE -> update(h.reinterpret(SoulEvents.VehicleEvent.SIZE));
            case SoulEvents.event.VEHICLE_BLOCK_COLLISION -> block(h.reinterpret(SoulEvents.VehicleBlockEvent.SIZE));
            case SoulEvents.event.VEHICLE_ENTITY_COLLISION ->
                collide(h.reinterpret(SoulEvents.VehicleCollisionEvent.SIZE));
            default -> null;
        };
    }

    private static Vehicle vehicle(MemorySegment e, long offset) {
        return EntityEvents.entity(e, offset) instanceof Vehicle v ? v : null;
    }

    /**
     * A boat or minecart about to be placed: not in its world yet, so its type is the one of the
     * placing player's boat or minecart item (a boat item and its entity share their key).
     */
    private static Events.State created(MemorySegment e) {
        if (!Events.listens(VehicleCreateEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SoulEvents.VehicleEvent.vehicle);
        if (v == null
                && EntityEvents.entity(e, SoulEvents.VehicleEvent.passenger) instanceof Player p
                && p.getWorld() instanceof VWorld w) {
            EntityType type = vehicleType(p.getInventory().getItemInMainHand());
            if (type == null) {
                type = vehicleType(p.getInventory().getItemInOffHand());
            }
            if (type != null
                    && VEntity.pending(w, Events.uuid(e, SoulEvents.VehicleEvent.vehicle), type, p.getLocation())
                            instanceof Vehicle pending) {
                v = pending;
            }
        }
        return v == null ? null : EventStates.Fire.of(e, new VehicleCreateEvent(v));
    }

    private static EntityType vehicleType(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return null;
        }
        EntityType type = VEntity.typeOf(item.getType().getKey().toString());
        return type.getEntityClass() != null && Vehicle.class.isAssignableFrom(type.getEntityClass()) ? type : null;
    }

    /** A damage source of a damage type key with the entity responsible. */
    private static DamageSource source(String typeKey, Entity attacker) {
        NamespacedKey k = NamespacedKey.fromString(typeKey);
        DamageType type = k == null ? null : Registry.DAMAGE_TYPE.get(k);
        DamageSource.Builder source = DamageSource.builder(type != null ? type : DamageType.GENERIC);
        if (attacker != null) {
            source.withCausingEntity(attacker).withDirectEntity(attacker);
        }
        return source.build();
    }

    private static Events.State damage(int kind, MemorySegment e) {
        boolean destroy = kind == SoulEvents.event.VEHICLE_DESTROY;
        if (!Events.listens(destroy ? VehicleDestroyEvent.class : VehicleDamageEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SoulEvents.VehicleDamageEvent.vehicle);
        if (v == null) {
            return null;
        }
        Entity attacker = EntityEvents.entity(e, SoulEvents.VehicleDamageEvent.attacker);
        DamageSource source = source(WorldEvents.key(e, SoulEvents.VehicleDamageEvent.damage_type), attacker);
        if (destroy) {
            return EventStates.Fire.of(e, new VehicleDestroyEvent(v, source, attacker));
        }
        double amount = e.get(JAVA_DOUBLE, SoulEvents.VehicleDamageEvent.damage);
        VehicleDamageEvent event = new VehicleDamageEvent(v, source, attacker, amount);
        return EventStates.Fire.of(
                e, event, () -> e.set(JAVA_DOUBLE, SoulEvents.VehicleDamageEvent.damage, event.getDamage()));
    }

    private static Events.State move(MemorySegment e) {
        if (!Events.listens(VehicleMoveEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SoulEvents.VehicleMoveEvent.vehicle);
        if (v == null) {
            return null;
        }
        Location to = Events.location(e, SoulEvents.VehicleMoveEvent.to);
        if (v instanceof VEntity ve) {
            ve.cacheLocation(to);
        }
        return EventStates.Fire.of(
                e, new VehicleMoveEvent(v, Events.location(e, SoulEvents.VehicleMoveEvent.from), to));
    }

    private static Events.State update(MemorySegment e) {
        if (!Events.listens(VehicleUpdateEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SoulEvents.VehicleEvent.vehicle);
        return v == null ? null : EventStates.Fire.of(e, new VehicleUpdateEvent(v));
    }

    private static Events.State block(MemorySegment e) {
        if (!Events.listens(VehicleBlockCollisionEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SoulEvents.VehicleBlockEvent.vehicle);
        if (v == null || !(v.getWorld() instanceof VWorld w)) {
            return null;
        }
        long vel = SoulEvents.VehicleBlockEvent.velocity;
        Vector velocity = new Vector(
                e.get(JAVA_DOUBLE, vel + SoulCore.Vec3.x),
                e.get(JAVA_DOUBLE, vel + SoulCore.Vec3.y),
                e.get(JAVA_DOUBLE, vel + SoulCore.Vec3.z));
        return EventStates.Fire.of(
                e,
                new VehicleBlockCollisionEvent(
                        v, WorldEvents.block(w, WorldEvents.pos(e, SoulEvents.VehicleBlockEvent.pos)), velocity));
    }

    /** Cancelling it stops both; the pick-up and the push can each be cancelled alone. */
    private static Events.State collide(MemorySegment e) {
        if (!Events.listens(VehicleEntityCollisionEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SoulEvents.VehicleCollisionEvent.vehicle);
        Entity other = EntityEvents.entity(e, SoulEvents.VehicleCollisionEvent.entity);
        if (v == null || other == null) {
            return null;
        }
        int flags = e.get(JAVA_INT, SoulEvents.VehicleCollisionEvent.flags);
        VehicleEntityCollisionEvent event = new VehicleEntityCollisionEvent(v, other);
        event.setPickupCancelled((flags & SoulEvents.vehicle_collision.NO_PICKUP) != 0);
        event.setCollisionCancelled((flags & SoulEvents.vehicle_collision.NO_COLLISION) != 0);
        return EventStates.Fire.of(e, event, () -> {
            int now = e.get(JAVA_INT, SoulEvents.VehicleCollisionEvent.flags)
                    & ~(SoulEvents.vehicle_collision.NO_PICKUP | SoulEvents.vehicle_collision.NO_COLLISION);
            if (event.isPickupCancelled()) {
                now |= SoulEvents.vehicle_collision.NO_PICKUP;
            }
            if (event.isCollisionCancelled()) {
                now |= SoulEvents.vehicle_collision.NO_COLLISION;
            }
            e.set(JAVA_INT, SoulEvents.VehicleCollisionEvent.flags, now);
        });
    }
}
