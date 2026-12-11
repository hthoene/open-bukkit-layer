// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import com.destroystokyo.paper.event.entity.CreeperIgniteEvent;
import com.destroystokyo.paper.event.entity.EndermanEscapeEvent;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import com.destroystokyo.paper.event.entity.ThrownEggHatchEvent;
import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent;
import io.papermc.paper.event.player.PlayerItemCooldownEvent;
import io.papermc.paper.event.player.PlayerItemGroupCooldownEvent;
import io.papermc.paper.event.player.PlayerNameEntityEvent;
import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.event.Event;
import org.bukkit.event.entity.BatToggleSleepEvent;
import org.bukkit.event.entity.CreeperPowerEvent;
import org.bukkit.event.entity.EnderDragonChangePhaseEvent;
import org.bukkit.event.entity.EntityAirChangeEvent;
import org.bukkit.event.entity.EntityBreakDoorEvent;
import org.bukkit.event.entity.EntityEnterLoveModeEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
import org.bukkit.event.entity.ExpBottleEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.FireworkExplodeEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.entity.SheepRegrowWoolEvent;
import org.bukkit.event.entity.SlimeSplitEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.event.player.PlayerUnleashEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulEvents;

/**
 * Native events 1.4 → Bukkit and Paper events: status effects ({@code ENTITY_POTION_EFFECT})
 * and the smaller actions of entities ({@code GAMEPLAY_ACTION}, {@code ENTITY_AIR_CHANGE},
 * {@code ENTITY_WORLD_CHANGE}), one record whose {@code action} names the event.
 */
final class ActionEvents {
    private ActionEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(EntityPotionEffectEvent.class, SoulEvents.event.ENTITY_POTION_EFFECT);
        m.put(EntityAirChangeEvent.class, SoulEvents.event.ENTITY_AIR_CHANGE);
        m.put(EntityAddToWorldEvent.class, SoulEvents.event.ENTITY_WORLD_CHANGE);
        m.put(EntityRemoveFromWorldEvent.class, SoulEvents.event.ENTITY_WORLD_CHANGE);
        m.put(EntityRemoveEvent.class, SoulEvents.event.ENTITY_WORLD_CHANGE);
        for (Class<? extends Event> c : List.<Class<? extends Event>>of(
                ExplosionPrimeEvent.class,
                EntityTeleportEvent.class,
                CreeperPowerEvent.class,
                SlimeSplitEvent.class,
                EntityEnterLoveModeEvent.class,
                PlayerShearEntityEvent.class,
                PlayerLeashEntityEvent.class,
                EntityUnleashEvent.class,
                PlayerUnleashEntityEvent.class,
                ExpBottleEvent.class,
                FireworkExplodeEvent.class,
                PlayerPickupExperienceEvent.class,
                org.bukkit.event.player.PlayerExpCooldownChangeEvent.class,
                PlayerItemCooldownEvent.class,
                PlayerItemGroupCooldownEvent.class,
                io.papermc.paper.event.entity.EntityKnockbackEvent.class,
                io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent.class,
                com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent.class,
                org.bukkit.event.entity.EntityKnockbackEvent.class,
                org.bukkit.event.entity.EntityKnockbackByEntityEvent.class,
                PlayerElytraBoostEvent.class,
                PlayerRiptideEvent.class,
                EntityBreakDoorEvent.class,
                SheepRegrowWoolEvent.class,
                BatToggleSleepEvent.class,
                EnderDragonChangePhaseEvent.class,
                PlayerNameEntityEvent.class,
                PlayerStopUsingItemEvent.class,
                EndermanEscapeEvent.class,
                CreeperIgniteEvent.class,
                ThrownEggHatchEvent.class,
                PlayerJumpEvent.class)) {
            m.put(c, SoulEvents.event.GAMEPLAY_ACTION);
        }
        TickActionEvents.kinds(m);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SoulEvents.event.ENTITY_POTION_EFFECT -> effect(h.reinterpret(SoulEvents.PotionEffectEvent.SIZE));
            case SoulEvents.event.GAMEPLAY_ACTION,
                    SoulEvents.event.ENTITY_AIR_CHANGE,
                    SoulEvents.event.ENTITY_WORLD_CHANGE,
                    SoulEvents.event.CLIENT_TICK_END,
                    SoulEvents.event.ENTITY_MOVE,
                    SoulEvents.event.PLAYER_CHUNK_SEND,
                    SoulEvents.event.ENTITY_COLLIDE,
                    SoulEvents.event.ENTITY_EFFECT_TICK,
                    SoulEvents.event.ENTITY_JUMP,
                    SoulEvents.event.ENTITY_PATHFIND,
                    TickActionEvents.KIND_ENDERMAN_ATTACK_PLAYER,
                    TickActionEvents.KIND_ENTITY_INSIDE_BLOCK,
                    TickActionEvents.KIND_SLIME_PATHFIND,
                    TickActionEvents.KIND_PLAYER_NATURAL_SPAWN -> action(h.reinterpret(SoulEvents.ActionEvent.SIZE));
            default -> null;
        };
    }

    // ----- status effects

    private static Events.State effect(MemorySegment e) {
        if (!Events.listens(EntityPotionEffectEvent.class)
                || !(EntityEvents.entity(e, SoulEvents.PotionEffectEvent.entity) instanceof LivingEntity who)) {
            return null;
        }
        String name = Api.keyName(e.get(JAVA_INT, SoulEvents.PotionEffectEvent.effect));
        NamespacedKey key = name == null ? null : NamespacedKey.fromString(name);
        PotionEffectType type = key == null ? null : org.bukkit.Registry.EFFECT.get(key);
        if (type == null) {
            return null;
        }
        PotionEffect old = state(
                e,
                type,
                SoulEvents.PotionEffectEvent.had_old,
                SoulEvents.PotionEffectEvent.old_amplifier,
                SoulEvents.PotionEffectEvent.old_duration,
                SoulEvents.PotionEffectEvent.old_flags);
        PotionEffect now = state(
                e,
                type,
                SoulEvents.PotionEffectEvent.has_new,
                SoulEvents.PotionEffectEvent.new_amplifier,
                SoulEvents.PotionEffectEvent.new_duration,
                SoulEvents.PotionEffectEvent.new_flags);
        EntityPotionEffectEvent.Action action = switch (e.get(JAVA_INT, SoulEvents.PotionEffectEvent.action)) {
            case SoulEvents.effect_action.CHANGED -> EntityPotionEffectEvent.Action.CHANGED;
            case SoulEvents.effect_action.CLEARED -> EntityPotionEffectEvent.Action.CLEARED;
            case SoulEvents.effect_action.REMOVED -> EntityPotionEffectEvent.Action.REMOVED;
            default -> EntityPotionEffectEvent.Action.ADDED;
        };
        Entity source = EntityEvents.entity(e, SoulEvents.PotionEffectEvent.source);
        EntityPotionEffectEvent event = new EntityPotionEffectEvent(
                who,
                old,
                now,
                source,
                effectCause(e.get(JAVA_INT, SoulEvents.PotionEffectEvent.cause)),
                action,
                e.get(JAVA_INT, SoulEvents.PotionEffectEvent.replace) != 0);
        return EventStates.Fire.of(
                e, event, () -> e.set(JAVA_INT, SoulEvents.PotionEffectEvent.replace, event.isOverride() ? 1 : 0));
    }

    private static PotionEffect state(
            MemorySegment e, PotionEffectType type, long present, long amplifier, long duration, long flagsAt) {
        if (e.get(JAVA_INT, present) == 0) {
            return null;
        }
        int flags = e.get(JAVA_INT, flagsAt);
        return new PotionEffect(
                type,
                e.get(JAVA_INT, duration),
                e.get(JAVA_INT, amplifier),
                (flags & SoulEntities_effect_flag.AMBIENT) != 0,
                (flags & SoulEntities_effect_flag.HIDE_PARTICLES) == 0,
                (flags & SoulEntities_effect_flag.HIDE_ICON) == 0);
    }

    /** The bits of {@code effect_flag}. */
    private static final class SoulEntities_effect_flag {
        static final int AMBIENT = org.openbukkit.abi.SoulEntities.effect_flag.AMBIENT;
        static final int HIDE_PARTICLES = org.openbukkit.abi.SoulEntities.effect_flag.HIDE_PARTICLES;
        static final int HIDE_ICON = org.openbukkit.abi.SoulEntities.effect_flag.HIDE_ICON;
    }

    private static EntityPotionEffectEvent.Cause effectCause(int c) {
        return switch (c) {
            case SoulEvents.effect_cause.AREA_EFFECT_CLOUD -> EntityPotionEffectEvent.Cause.AREA_EFFECT_CLOUD;
            case SoulEvents.effect_cause.ARROW -> EntityPotionEffectEvent.Cause.ARROW;
            case SoulEvents.effect_cause.ATTACK -> EntityPotionEffectEvent.Cause.ATTACK;
            case SoulEvents.effect_cause.AXOLOTL -> EntityPotionEffectEvent.Cause.AXOLOTL;
            case SoulEvents.effect_cause.BEACON -> EntityPotionEffectEvent.Cause.BEACON;
            case SoulEvents.effect_cause.COMMAND -> EntityPotionEffectEvent.Cause.COMMAND;
            case SoulEvents.effect_cause.CONDUIT -> EntityPotionEffectEvent.Cause.CONDUIT;
            case SoulEvents.effect_cause.CONVERSION -> EntityPotionEffectEvent.Cause.CONVERSION;
            case SoulEvents.effect_cause.DEATH -> EntityPotionEffectEvent.Cause.DEATH;
            case SoulEvents.effect_cause.DOLPHIN -> EntityPotionEffectEvent.Cause.DOLPHIN;
            case SoulEvents.effect_cause.EXPIRATION -> EntityPotionEffectEvent.Cause.EXPIRATION;
            case SoulEvents.effect_cause.FOOD -> EntityPotionEffectEvent.Cause.FOOD;
            case SoulEvents.effect_cause.ILLUSION -> EntityPotionEffectEvent.Cause.ILLUSION;
            case SoulEvents.effect_cause.MILK -> EntityPotionEffectEvent.Cause.MILK;
            case SoulEvents.effect_cause.POTION_DRINK -> EntityPotionEffectEvent.Cause.POTION_DRINK;
            case SoulEvents.effect_cause.POTION_SPLASH -> EntityPotionEffectEvent.Cause.POTION_SPLASH;
            case SoulEvents.effect_cause.SPIDER_SPAWN -> EntityPotionEffectEvent.Cause.SPIDER_SPAWN;
            case SoulEvents.effect_cause.TOTEM -> EntityPotionEffectEvent.Cause.TOTEM;
            case SoulEvents.effect_cause.TURTLE_HELMET -> EntityPotionEffectEvent.Cause.TURTLE_HELMET;
            case SoulEvents.effect_cause.VILLAGER_TRADE -> EntityPotionEffectEvent.Cause.VILLAGER_TRADE;
            case SoulEvents.effect_cause.WARDEN -> EntityPotionEffectEvent.Cause.WARDEN;
            case SoulEvents.effect_cause.WITHER_ROSE -> EntityPotionEffectEvent.Cause.WITHER_ROSE;
            case SoulEvents.effect_cause.NAUTILUS -> EntityPotionEffectEvent.Cause.NAUTILUS;
            case SoulEvents.effect_cause.PATROL_CAPTAIN -> EntityPotionEffectEvent.Cause.PATROL_CAPTAIN;
            case SoulEvents.effect_cause.PLUGIN -> EntityPotionEffectEvent.Cause.PLUGIN;
            default -> EntityPotionEffectEvent.Cause.UNKNOWN;
        };
    }

    // ----- actions

    /** The fields of one action record. */
    record A(MemorySegment e, Entity entity, Entity other, int cause) {
        int value() {
            return e.get(JAVA_INT, SoulEvents.ActionEvent.value);
        }

        int extra() {
            return e.get(JAVA_INT, SoulEvents.ActionEvent.extra);
        }

        int flags() {
            return e.get(JAVA_INT, SoulEvents.ActionEvent.flags);
        }

        double amount() {
            return e.get(JAVA_DOUBLE, SoulEvents.ActionEvent.amount);
        }

        ItemStack item() {
            return WorldEvents.stack(e, SoulEvents.ActionEvent.item);
        }

        ItemStack otherItem() {
            return WorldEvents.stack(e, SoulEvents.ActionEvent.other_item);
        }

        String key() {
            return Api.keyName(e.get(JAVA_INT, SoulEvents.ActionEvent.key));
        }

        Location from() {
            return Events.location(e, SoulEvents.ActionEvent.from);
        }

        Location to() {
            return Events.location(e, SoulEvents.ActionEvent.to);
        }

        Vector vector() {
            return to().toVector();
        }

        Block block() {
            if (entity == null) {
                return null;
            }
            long p = SoulEvents.ActionEvent.pos;
            return entity.getWorld()
                    .getBlockAt(
                            e.get(JAVA_INT, p + SoulCore.BlockPos.x),
                            e.get(JAVA_INT, p + SoulCore.BlockPos.y),
                            e.get(JAVA_INT, p + SoulCore.BlockPos.z));
        }

        EquipmentSlot hand() {
            return cause == 1 ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        }

        void value(int v) {
            e.set(JAVA_INT, SoulEvents.ActionEvent.value, v);
        }

        void flags(boolean on) {
            e.set(JAVA_INT, SoulEvents.ActionEvent.flags, on ? 1 : 0);
        }

        void amount(double v) {
            e.set(JAVA_DOUBLE, SoulEvents.ActionEvent.amount, v);
        }

        void to(Vector v) {
            Location l = to();
            l.setX(v.getX());
            l.setY(v.getY());
            l.setZ(v.getZ());
            Events.writeLocation(e, SoulEvents.ActionEvent.to, l);
        }
    }

    private static Events.State action(MemorySegment e) {
        A a = new A(
                e,
                EntityEvents.entity(e, SoulEvents.ActionEvent.entity, SoulEvents.ActionEvent.kind),
                EntityEvents.entity(e, SoulEvents.ActionEvent.other, SoulEvents.ActionEvent.other_kind),
                e.get(JAVA_INT, SoulEvents.ActionEvent.cause));
        if (a.entity == null) {
            return null;
        }
        int action = e.get(JAVA_INT, SoulEvents.ActionEvent.action);
        return switch (action) {
            case SoulEvents.gameplay_action.EXPLOSION_PRIME -> {
                if (!Events.listens(ExplosionPrimeEvent.class)) {
                    yield null;
                }
                ExplosionPrimeEvent ev = new ExplosionPrimeEvent(a.entity, (float) a.amount(), (a.flags() & 1) != 0);
                yield EventStates.Fire.of(e, ev, () -> {
                    a.amount(ev.getRadius());
                    a.flags(ev.getFire());
                });
            }
            case SoulEvents.gameplay_action.ENTITY_TELEPORT -> {
                if (!Events.listens(EntityTeleportEvent.class)) {
                    yield null;
                }
                EntityTeleportEvent ev = new EntityTeleportEvent(a.entity, a.from(), a.to());
                yield EventStates.Fire.of(e, ev, () -> {
                    if (ev.getTo() == null) {
                        ev.setCancelled(true);
                    } else {
                        Events.writeLocation(e, SoulEvents.ActionEvent.to, ev.getTo());
                    }
                });
            }
            case SoulEvents.gameplay_action.CREEPER_POWER -> {
                if (!Events.listens(CreeperPowerEvent.class) || !(a.entity instanceof Creeper c)) {
                    yield null;
                }
                yield EventStates.Fire.of(
                        e,
                        a.other instanceof LightningStrike l
                                ? new CreeperPowerEvent(c, l, CreeperPowerEvent.PowerCause.LIGHTNING)
                                : new CreeperPowerEvent(c, CreeperPowerEvent.PowerCause.SET_ON));
            }
            case SoulEvents.gameplay_action.SLIME_SPLIT -> {
                if (!Events.listens(SlimeSplitEvent.class) || !(a.entity instanceof Slime slime)) {
                    yield null;
                }
                SlimeSplitEvent ev = new SlimeSplitEvent(slime, a.value());
                yield EventStates.Fire.of(e, ev, () -> a.value(ev.getCount()));
            }
            case SoulEvents.gameplay_action.ENTER_LOVE_MODE -> {
                if (!Events.listens(EntityEnterLoveModeEvent.class) || !(a.entity instanceof Animals animal)) {
                    yield null;
                }
                EntityEnterLoveModeEvent ev = new EntityEnterLoveModeEvent(
                        animal, a.other instanceof HumanEntity human ? human : null, a.value());
                yield EventStates.Fire.of(e, ev, () -> a.value(ev.getTicksInLove()));
            }
            case SoulEvents.gameplay_action.SHEAR_ENTITY -> {
                if (!Events.listens(PlayerShearEntityEvent.class)
                        || !(a.entity instanceof Player p)
                        || a.other == null) {
                    yield null;
                }
                yield EventStates.Fire.of(
                        e, new PlayerShearEntityEvent(p, a.other, a.item(), a.hand(), new ArrayList<>()));
            }
            case SoulEvents.gameplay_action.LEASH_ENTITY -> {
                Entity holder = EntityEvents.entity(e, SoulEvents.ActionEvent.holder);
                if (!Events.listens(PlayerLeashEntityEvent.class) || !(a.other instanceof Player p) || holder == null) {
                    yield null;
                }
                yield EventStates.Fire.of(e, new PlayerLeashEntityEvent(a.entity, holder, p, a.hand()));
            }
            case SoulEvents.gameplay_action.UNLEASH_ENTITY -> unleash(a);
            case SoulEvents.gameplay_action.CLIENT_TICK_END,
                    SoulEvents.gameplay_action.ENTITY_MOVE,
                    SoulEvents.gameplay_action.PLAYER_CHUNK_LOAD,
                    SoulEvents.gameplay_action.PLAYER_CHUNK_UNLOAD,
                    SoulEvents.gameplay_action.ENTITY_COLLIDE,
                    SoulEvents.gameplay_action.EFFECT_TICK,
                    SoulEvents.gameplay_action.ENTITY_JUMP,
                    SoulEvents.gameplay_action.ENTITY_PATHFIND,
                    SoulEvents.gameplay_action.PLAYER_VELOCITY,
                    SoulEvents.gameplay_action.FAIL_MOVE,
                    TickActionEvents.ENDERMAN_ATTACK_PLAYER,
                    TickActionEvents.SPIN_ATTACK,
                    TickActionEvents.INSIDE_BLOCK,
                    TickActionEvents.SLIME_SWIM,
                    TickActionEvents.SLIME_TARGET,
                    TickActionEvents.SLIME_WANDER,
                    TickActionEvents.SLIME_CHANGE_DIRECTION,
                    TickActionEvents.PLAYER_NATURAL_SPAWN,
                    TickActionEvents.ENTITY_INTERACT -> TickActionEvents.create(action, a);
            default -> ActionEventsMore.create(action, a);
        };
    }

    private static Events.State unleash(A a) {
        boolean drop = (a.flags() & 1) != 0;
        if (a.other instanceof Player p) {
            if (!Events.listens(PlayerUnleashEntityEvent.class)) {
                return null;
            }
            PlayerUnleashEntityEvent ev = new PlayerUnleashEntityEvent(a.entity, p, EquipmentSlot.HAND, drop);
            return EventStates.Fire.of(a.e, ev, () -> a.flags(ev.isDropLeash()));
        }
        if (!Events.listens(EntityUnleashEvent.class)) {
            return null;
        }
        EntityUnleashEvent.UnleashReason reason = switch (a.cause) {
            case SoulEvents.unleash_reason.HOLDER_GONE -> EntityUnleashEvent.UnleashReason.HOLDER_GONE;
            case SoulEvents.unleash_reason.DISTANCE -> EntityUnleashEvent.UnleashReason.DISTANCE;
            case SoulEvents.unleash_reason.LEASHED_GONE -> EntityUnleashEvent.UnleashReason.LEASHED_GONE;
            case SoulEvents.unleash_reason.PLAYER_UNLEASH -> EntityUnleashEvent.UnleashReason.PLAYER_UNLEASH;
            default -> EntityUnleashEvent.UnleashReason.UNKNOWN;
        };
        EntityUnleashEvent ev = new EntityUnleashEvent(a.entity, reason, drop);
        return EventStates.Fire.of(a.e, ev, () -> a.flags(ev.isDropLeash()));
    }
}
