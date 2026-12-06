// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEvents;
import java.lang.foreign.MemorySegment;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.inventory.EquipmentSlot;

import static dev.soulshale.bukkit.Events.uuid;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Native events of living things → Bukkit events: food level, regained health, catching fire,
 * bow shots, entities changing blocks and splash potions.
 */
final class LivingEvents {
    private LivingEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(FoodLevelChangeEvent.class, SsEvents.event.PLAYER_FOOD_LEVEL_CHANGE);
        m.put(EntityRegainHealthEvent.class, SsEvents.event.ENTITY_REGAIN_HEALTH);
        m.put(EntityCombustEvent.class, SsEvents.event.ENTITY_COMBUST);
        m.put(EntityCombustByEntityEvent.class, SsEvents.event.ENTITY_COMBUST);
        m.put(EntityCombustByBlockEvent.class, SsEvents.event.ENTITY_COMBUST);
        m.put(EntityShootBowEvent.class, SsEvents.event.ENTITY_SHOOT_BOW);
        m.put(EntityChangeBlockEvent.class, SsEvents.event.ENTITY_CHANGE_BLOCK);
        m.put(PotionSplashEvent.class, SsEvents.event.POTION_SPLASH);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.PLAYER_FOOD_LEVEL_CHANGE -> food(h.reinterpret(SsEvents.FoodLevelEvent.SIZE));
            case SsEvents.event.ENTITY_REGAIN_HEALTH -> regain(h.reinterpret(SsEvents.RegainHealthEvent.SIZE));
            case SsEvents.event.ENTITY_COMBUST -> combust(h.reinterpret(SsEvents.CombustEvent.SIZE));
            case SsEvents.event.ENTITY_SHOOT_BOW -> shoot(h.reinterpret(SsEvents.ShootBowEvent.SIZE));
            case SsEvents.event.ENTITY_CHANGE_BLOCK -> changeBlock(h.reinterpret(SsEvents.ChangeBlockEvent.SIZE));
            case SsEvents.event.POTION_SPLASH -> splash(h.reinterpret(SsEvents.PotionSplashEvent.SIZE));
            default -> null;
        };
    }

    /** An entity of the event's world (the context's), a player wherever it is; null for none. */
    private static Entity entity(MemorySegment e, long offset) {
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

    private static Events.State food(MemorySegment e) {
        if (!Events.listens(FoodLevelChangeEvent.class)
                || !(Layer.server.players.get(uuid(e, SsEvents.FoodLevelEvent.player)) instanceof HumanEntity who)) {
            return null;
        }
        var item = WorldEvents.stack(e, SsEvents.FoodLevelEvent.item);
        var event = new FoodLevelChangeEvent(who, e.get(JAVA_INT, SsEvents.FoodLevelEvent.food_level),
                item.getType().isAir() ? null : item);
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SsEvents.FoodLevelEvent.food_level, event.getFoodLevel()));
    }

    private static Events.State regain(MemorySegment e) {
        Entity who = entity(e, SsEvents.RegainHealthEvent.entity);
        if (who == null || !Events.listens(EntityRegainHealthEvent.class)) {
            return null;
        }
        EntityRegainHealthEvent.RegainReason reason = switch (e.get(JAVA_INT, SsEvents.RegainHealthEvent.reason)) {
            case SsEvents.regain_reason.REGEN -> EntityRegainHealthEvent.RegainReason.REGEN;
            case SsEvents.regain_reason.SATIATED -> EntityRegainHealthEvent.RegainReason.SATIATED;
            case SsEvents.regain_reason.EATING -> EntityRegainHealthEvent.RegainReason.EATING;
            case SsEvents.regain_reason.ENDER_CRYSTAL -> EntityRegainHealthEvent.RegainReason.ENDER_CRYSTAL;
            case SsEvents.regain_reason.MAGIC -> EntityRegainHealthEvent.RegainReason.MAGIC;
            case SsEvents.regain_reason.MAGIC_REGEN -> EntityRegainHealthEvent.RegainReason.MAGIC_REGEN;
            case SsEvents.regain_reason.WITHER_SPAWN -> EntityRegainHealthEvent.RegainReason.WITHER_SPAWN;
            case SsEvents.regain_reason.WITHER -> EntityRegainHealthEvent.RegainReason.WITHER;
            default -> EntityRegainHealthEvent.RegainReason.CUSTOM;
        };
        boolean fast = NativeProps.hasEvents18() && e.get(JAVA_INT, SsEvents.RegainHealthEvent.fast) != 0;
        var event = new EntityRegainHealthEvent(who, e.get(JAVA_FLOAT, SsEvents.RegainHealthEvent.amount), reason, fast);
        return EventStates.Fire.of(e, event,
                () -> e.set(JAVA_FLOAT, SsEvents.RegainHealthEvent.amount, (float) event.getAmount()));
    }

    private static Events.State combust(MemorySegment e) {
        Entity who = entity(e, SsEvents.CombustEvent.entity);
        if (who == null || !Events.listens(EntityCombustEvent.class)) {
            return null;
        }
        float seconds = e.get(JAVA_FLOAT, SsEvents.CombustEvent.seconds);
        EntityCombustEvent event = switch (e.get(JAVA_INT, SsEvents.CombustEvent.cause)) {
            case SsEvents.combust_cause.ENTITY -> {
                Entity by = entity(e, SsEvents.CombustEvent.combuster);
                yield by == null ? new EntityCombustEvent(who, seconds) : new EntityCombustByEntityEvent(by, who, seconds);
            }
            case SsEvents.combust_cause.BLOCK -> who.getWorld() instanceof VWorld w
                    ? new EntityCombustByBlockEvent(WorldEvents.block(w, WorldEvents.pos(e, SsEvents.CombustEvent.pos)), who, seconds)
                    : new EntityCombustEvent(who, seconds);
            default -> new EntityCombustEvent(who, seconds);
        };
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_FLOAT, SsEvents.CombustEvent.seconds, event.getDuration()));
    }

    private static Events.State shoot(MemorySegment e) {
        if (!Events.listens(EntityShootBowEvent.class)
                || !(entity(e, SsEvents.ShootBowEvent.shooter) instanceof LivingEntity shooter)
                || !(shooter.getWorld() instanceof VWorld w)) {
            return null;
        }
        Location at = shooter.getEyeLocation();
        Entity projectile = VEntity.pending(w, uuid(e, SsEvents.ShootBowEvent.projectile),
                VEntity.typeOf(WorldEvents.key(e, SsEvents.ShootBowEvent.projectile_kind)), at);
        EquipmentSlot hand = e.get(JAVA_INT, SsEvents.ShootBowEvent.hand) == SsCore.hand.OFF ? EquipmentSlot.OFF_HAND
                : EquipmentSlot.HAND;
        var event = new EntityShootBowEvent(shooter, WorldEvents.stack(e, SsEvents.ShootBowEvent.bow),
                WorldEvents.stack(e, SsEvents.ShootBowEvent.consumable), projectile, hand,
                e.get(JAVA_FLOAT, SsEvents.ShootBowEvent.force), true);
        return EventStates.Fire.of(e, event);
    }

    private static Events.State changeBlock(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.ChangeBlockEvent.world);
        if (w == null || !Events.listens(EntityChangeBlockEvent.class)) {
            return null;
        }
        UUID id = uuid(e, SsEvents.ChangeBlockEvent.entity);
        VPlayer p = Layer.server.players.get(id);
        Entity who = p != null ? p : WorldEvents.entity(w, id, WorldEvents.key(e, SsEvents.ChangeBlockEvent.kind));
        if (who == null) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.ChangeBlockEvent.pos));
        return EventStates.Fire.of(e,
                new EntityChangeBlockEvent(who, block, VBlockData.of(e.get(JAVA_INT, SsEvents.ChangeBlockEvent.state))));
    }

    /** The potion's reach: plugins may change the intensities (0 or less leaves an entity out). */
    private static Events.State splash(MemorySegment e) {
        if (!Events.listens(PotionSplashEvent.class) || !(entity(e, SsEvents.PotionSplashEvent.potion) instanceof ThrownPotion potion)) {
            return null;
        }
        int n = WorldEvents.count(e, SsEvents.PotionSplashEvent.entities);
        MemorySegment ids = WorldEvents.items(e, SsEvents.PotionSplashEvent.entities, SsCore.Uuid.SIZE);
        MemorySegment values = WorldEvents.items(e, SsEvents.PotionSplashEvent.intensities, JAVA_DOUBLE.byteSize());
        Map<LivingEntity, Double> affected = new HashMap<>();
        LivingEntity[] order = new LivingEntity[n];
        for (int i = 0; i < n; i++) {
            if (entity(ids, i * SsCore.Uuid.SIZE) instanceof LivingEntity l) {
                order[i] = l;
                affected.put(l, values.getAtIndex(JAVA_DOUBLE, i));
            }
        }
        var event = new PotionSplashEvent(potion, affected);
        return EventStates.Fire.of(e, event, () -> {
            for (int i = 0; i < n; i++) {
                if (order[i] != null) {
                    values.setAtIndex(JAVA_DOUBLE, i, Math.max(0, event.getIntensity(order[i])));
                }
            }
        });
    }
}
