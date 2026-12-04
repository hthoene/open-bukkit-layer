// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEvents;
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

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Native vehicle events → Bukkit events: boats and minecarts placed, damaged, destroyed, moving,
 * ticking and colliding with blocks and entities. Moves and ticks come every tick: nothing is
 * built unless a listener exists.
 */
final class VehicleEvents {
    private VehicleEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(VehicleCreateEvent.class, SsEvents.event.VEHICLE_CREATE);
        m.put(VehicleDamageEvent.class, SsEvents.event.VEHICLE_DAMAGE);
        m.put(VehicleDestroyEvent.class, SsEvents.event.VEHICLE_DESTROY);
        m.put(VehicleMoveEvent.class, SsEvents.event.VEHICLE_MOVE);
        m.put(VehicleUpdateEvent.class, SsEvents.event.VEHICLE_UPDATE);
        m.put(VehicleBlockCollisionEvent.class, SsEvents.event.VEHICLE_BLOCK_COLLISION);
        m.put(VehicleEntityCollisionEvent.class, SsEvents.event.VEHICLE_ENTITY_COLLISION);
        // Its handler list is the two collision events' (EventStates.implied adds the block one).
        m.put(VehicleCollisionEvent.class, SsEvents.event.VEHICLE_ENTITY_COLLISION);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.VEHICLE_CREATE -> created(h.reinterpret(SsEvents.VehicleEvent.SIZE));
            case SsEvents.event.VEHICLE_DAMAGE, SsEvents.event.VEHICLE_DESTROY -> damage(kind, h.reinterpret(SsEvents.VehicleDamageEvent.SIZE));
            case SsEvents.event.VEHICLE_MOVE -> move(h.reinterpret(SsEvents.VehicleMoveEvent.SIZE));
            case SsEvents.event.VEHICLE_UPDATE -> update(h.reinterpret(SsEvents.VehicleEvent.SIZE));
            case SsEvents.event.VEHICLE_BLOCK_COLLISION -> block(h.reinterpret(SsEvents.VehicleBlockEvent.SIZE));
            case SsEvents.event.VEHICLE_ENTITY_COLLISION -> collide(h.reinterpret(SsEvents.VehicleCollisionEvent.SIZE));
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
        Vehicle v = vehicle(e, SsEvents.VehicleEvent.vehicle);
        if (v == null && EntityEvents.entity(e, SsEvents.VehicleEvent.passenger) instanceof Player p
                && p.getWorld() instanceof VWorld w) {
            EntityType type = vehicleType(p.getInventory().getItemInMainHand());
            if (type == null) {
                type = vehicleType(p.getInventory().getItemInOffHand());
            }
            if (type != null && VEntity.pending(w, Events.uuid(e, SsEvents.VehicleEvent.vehicle), type, p.getLocation())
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
        boolean destroy = kind == SsEvents.event.VEHICLE_DESTROY;
        if (!Events.listens(destroy ? VehicleDestroyEvent.class : VehicleDamageEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SsEvents.VehicleDamageEvent.vehicle);
        if (v == null) {
            return null;
        }
        Entity attacker = EntityEvents.entity(e, SsEvents.VehicleDamageEvent.attacker);
        DamageSource source = source(WorldEvents.key(e, SsEvents.VehicleDamageEvent.damage_type), attacker);
        if (destroy) {
            return EventStates.Fire.of(e, new VehicleDestroyEvent(v, source, attacker));
        }
        double amount = e.get(JAVA_DOUBLE, SsEvents.VehicleDamageEvent.damage);
        VehicleDamageEvent event = new VehicleDamageEvent(v, source, attacker, amount);
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_DOUBLE, SsEvents.VehicleDamageEvent.damage, event.getDamage()));
    }

    private static Events.State move(MemorySegment e) {
        if (!Events.listens(VehicleMoveEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SsEvents.VehicleMoveEvent.vehicle);
        if (v == null) {
            return null;
        }
        Location to = Events.location(e, SsEvents.VehicleMoveEvent.to);
        if (v instanceof VEntity ve) {
            ve.cacheLocation(to);
        }
        return EventStates.Fire.of(e, new VehicleMoveEvent(v, Events.location(e, SsEvents.VehicleMoveEvent.from), to));
    }

    private static Events.State update(MemorySegment e) {
        if (!Events.listens(VehicleUpdateEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SsEvents.VehicleEvent.vehicle);
        return v == null ? null : EventStates.Fire.of(e, new VehicleUpdateEvent(v));
    }

    private static Events.State block(MemorySegment e) {
        if (!Events.listens(VehicleBlockCollisionEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SsEvents.VehicleBlockEvent.vehicle);
        if (v == null || !(v.getWorld() instanceof VWorld w)) {
            return null;
        }
        long vel = SsEvents.VehicleBlockEvent.velocity;
        Vector velocity = new Vector(e.get(JAVA_DOUBLE, vel + SsCore.Vec3.x), e.get(JAVA_DOUBLE, vel + SsCore.Vec3.y),
                e.get(JAVA_DOUBLE, vel + SsCore.Vec3.z));
        return EventStates.Fire.of(e, new VehicleBlockCollisionEvent(v, WorldEvents.block(w, WorldEvents.pos(e, SsEvents.VehicleBlockEvent.pos)),
                velocity));
    }

    /** Cancelling it stops both; the pick-up and the push can each be cancelled alone. */
    private static Events.State collide(MemorySegment e) {
        if (!Events.listens(VehicleEntityCollisionEvent.class)) {
            return null;
        }
        Vehicle v = vehicle(e, SsEvents.VehicleCollisionEvent.vehicle);
        Entity other = EntityEvents.entity(e, SsEvents.VehicleCollisionEvent.entity);
        if (v == null || other == null) {
            return null;
        }
        int flags = e.get(JAVA_INT, SsEvents.VehicleCollisionEvent.flags);
        VehicleEntityCollisionEvent event = new VehicleEntityCollisionEvent(v, other);
        event.setPickupCancelled((flags & SsEvents.vehicle_collision.NO_PICKUP) != 0);
        event.setCollisionCancelled((flags & SsEvents.vehicle_collision.NO_COLLISION) != 0);
        return EventStates.Fire.of(e, event, () -> {
            int now = e.get(JAVA_INT, SsEvents.VehicleCollisionEvent.flags)
                    & ~(SsEvents.vehicle_collision.NO_PICKUP | SsEvents.vehicle_collision.NO_COLLISION);
            if (event.isPickupCancelled()) {
                now |= SsEvents.vehicle_collision.NO_PICKUP;
            }
            if (event.isCollisionCancelled()) {
                now |= SsEvents.vehicle_collision.NO_COLLISION;
            }
            e.set(JAVA_INT, SsEvents.VehicleCollisionEvent.flags, now);
        });
    }
}
