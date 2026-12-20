// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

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
import java.util.ArrayList;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Bat;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Egg;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.ThrownExpBottle;
import org.bukkit.event.Event;
import org.bukkit.event.entity.BatToggleSleepEvent;
import org.bukkit.event.entity.EnderDragonChangePhaseEvent;
import org.bukkit.event.entity.EntityAirChangeEvent;
import org.bukkit.event.entity.EntityBreakDoorEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.ExpBottleEvent;
import org.bukkit.event.entity.FireworkExplodeEvent;
import org.bukkit.event.entity.SheepRegrowWoolEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.util.Vector;
import org.openbukkit.abi.SoulEvents;

/**
 * The rest of {@link ActionEvents}: experience, armour, cooldowns, knockback, air, boosts and
 * the actions of single mob kinds, and entities entering and leaving the world.
 */
final class ActionEventsMore {
    private ActionEventsMore() {}

    static Events.State create(int action, ActionEvents.A a) {
        return switch (action) {
            case SoulEvents.gameplay_action.EXP_BOTTLE -> {
                if (!Events.listens(ExpBottleEvent.class) || !(a.entity() instanceof ThrownExpBottle b)) {
                    yield null;
                }
                ExpBottleEvent ev = new ExpBottleEvent(b, a.other(), a.block(), null, a.value());
                ev.setShowEffect((a.flags() & 1) != 0);
                yield EventStates.Fire.of(a.e(), ev, () -> {
                    a.value(ev.getExperience());
                    a.flags(ev.getShowEffect());
                });
            }
            case SoulEvents.gameplay_action.FIREWORK_EXPLODE ->
                a.entity() instanceof Firework f && Events.listens(FireworkExplodeEvent.class)
                        ? EventStates.Fire.of(a.e(), new FireworkExplodeEvent(f))
                        : null;
            case SoulEvents.gameplay_action.PICKUP_EXPERIENCE -> pickupExperience(a);
            case SoulEvents.gameplay_action.ITEM_COOLDOWN -> cooldown(a);
            case SoulEvents.gameplay_action.KNOCKBACK -> knockback(a);
            case SoulEvents.gameplay_action.AIR_CHANGE -> {
                if (!Events.listens(EntityAirChangeEvent.class)) {
                    yield null;
                }
                EntityAirChangeEvent ev = new EntityAirChangeEvent(a.entity(), a.value());
                yield EventStates.Fire.of(a.e(), ev, () -> a.value(ev.getAmount()));
            }
            case SoulEvents.gameplay_action.ELYTRA_BOOST -> {
                if (!Events.listens(PlayerElytraBoostEvent.class)
                        || !(a.entity() instanceof Player p)
                        || !(a.other() instanceof Firework f)) {
                    yield null;
                }
                PlayerElytraBoostEvent ev = new PlayerElytraBoostEvent(p, a.item(), f, a.hand());
                ev.setShouldConsume((a.flags() & 1) != 0);
                yield EventStates.Fire.of(a.e(), ev, () -> a.flags(ev.shouldConsume()));
            }
            case SoulEvents.gameplay_action.RIPTIDE -> {
                if (!Events.listens(PlayerRiptideEvent.class) || !(a.entity() instanceof Player p)) {
                    yield null;
                }
                PlayerRiptideEvent ev = new PlayerRiptideEvent(p, a.item(), a.vector());
                yield EventStates.Fire.of(a.e(), ev, () -> a.to(ev.getVelocity()));
            }
            case SoulEvents.gameplay_action.BREAK_DOOR -> {
                Block door = a.block();
                if (!Events.listens(EntityBreakDoorEvent.class)
                        || !(a.entity() instanceof LivingEntity l)
                        || door == null) {
                    yield null;
                }
                yield EventStates.Fire.of(a.e(), new EntityBreakDoorEvent(l, door, door.getBlockData()));
            }
            case SoulEvents.gameplay_action.SHEEP_REGROW_WOOL ->
                a.entity() instanceof Sheep s && Events.listens(SheepRegrowWoolEvent.class)
                        ? EventStates.Fire.of(a.e(), new SheepRegrowWoolEvent(s))
                        : null;
            case SoulEvents.gameplay_action.BAT_TOGGLE_SLEEP ->
                a.entity() instanceof Bat b && Events.listens(BatToggleSleepEvent.class)
                        ? EventStates.Fire.of(a.e(), new BatToggleSleepEvent(b, (a.flags() & 1) == 0))
                        : null;
            case SoulEvents.gameplay_action.ADD_TO_WORLD ->
                Events.listens(EntityAddToWorldEvent.class)
                        ? EventStates.Fire.of(
                                a.e(),
                                new EntityAddToWorldEvent(a.entity(), a.entity().getWorld()))
                        : null;
            case SoulEvents.gameplay_action.REMOVE_FROM_WORLD -> removed(a);
            case SoulEvents.gameplay_action.DRAGON_PHASE -> dragon(a);
            case SoulEvents.gameplay_action.NAME_ENTITY -> {
                if (!Events.listens(PlayerNameEntityEvent.class)
                        || !(a.entity() instanceof Player p)
                        || !(a.other() instanceof LivingEntity named)) {
                    yield null;
                }
                net.kyori.adventure.text.Component name =
                        a.item().hasItemMeta() ? a.item().getItemMeta().customName() : null;
                yield EventStates.Fire.of(a.e(), new PlayerNameEntityEvent(p, named, name, true));
            }
            case SoulEvents.gameplay_action.STOP_USING_ITEM ->
                a.entity() instanceof Player p && Events.listens(PlayerStopUsingItemEvent.class)
                        ? EventStates.Fire.of(a.e(), new PlayerStopUsingItemEvent(p, a.item(), a.value()))
                        : null;
            case SoulEvents.gameplay_action.ENDERMAN_ESCAPE -> escape(a);
            case SoulEvents.gameplay_action.CREEPER_IGNITE -> {
                if (!Events.listens(CreeperIgniteEvent.class) || !(a.entity() instanceof Creeper c)) {
                    yield null;
                }
                CreeperIgniteEvent ev = new CreeperIgniteEvent(c, (a.flags() & 1) != 0);
                yield EventStates.Fire.of(a.e(), ev, () -> a.flags(ev.isIgnited()));
            }
            case SoulEvents.gameplay_action.EGG_HATCH -> hatch(a);
            case SoulEvents.gameplay_action.PLAYER_JUMP ->
                a.entity() instanceof Player p && Events.listens(PlayerJumpEvent.class)
                        ? EventStates.Fire.of(a.e(), new PlayerJumpEvent(p, a.from(), a.to()))
                        : null;
            default -> ProtectionEvents.action(action, a);
        };
    }

    private static Events.State cooldown(ActionEvents.A a) {
        if (!(a.entity() instanceof Player p)
                || !EventStates.listens(PlayerItemCooldownEvent.class, PlayerItemGroupCooldownEvent.class)) {
            return null;
        }
        String group = a.key();
        NamespacedKey key = group == null ? null : NamespacedKey.fromString(group);
        if (key == null) {
            return null;
        }
        PlayerItemCooldownEvent ev = new PlayerItemCooldownEvent(p, a.item().getType(), key, a.value());
        return EventStates.Fire.of(a.e(), ev, () -> a.value(ev.getCooldown()));
    }

    /**
     * Paper's {@code PlayerPickupExperienceEvent}, then (when it goes through) Bukkit's
     * {@code PlayerExpCooldownChangeEvent} of the pickup's cooldown, which a listener may change (events 1.19).
     */
    private static Events.State pickupExperience(ActionEvents.A a) {
        if (!(a.entity() instanceof Player p) || !(a.other() instanceof ExperienceOrb o)) {
            return null;
        }
        boolean cooldown =
                NativeProps.hasEvents19() && Events.listens(org.bukkit.event.player.PlayerExpCooldownChangeEvent.class);
        if (!Events.listens(PlayerPickupExperienceEvent.class) && !cooldown) {
            return null;
        }
        List<Event> events = new ArrayList<>();
        if (Events.listens(PlayerPickupExperienceEvent.class)) {
            events.add(new PlayerPickupExperienceEvent(p, o));
        }
        org.bukkit.event.player.PlayerExpCooldownChangeEvent change = cooldown
                ? new org.bukkit.event.player.PlayerExpCooldownChangeEvent(
                        p, a.value(), org.bukkit.event.player.PlayerExpCooldownChangeEvent.ChangeReason.PICKUP_ORB)
                : null;
        if (change != null) {
            events.add(change);
        }
        // the cooldown's event only after a pickup that went through
        return new EventStates.Fire(a.e(), events, change == null ? null : () -> a.value(change.getNewCooldown()))
                .chain();
    }

    private static Events.State knockback(ActionEvents.A a) {
        Vector push = a.vector();
        float strength = (float) a.amount();
        // Bukkit's final knockback is the velocity the entity ends with: its current one plus the push.
        // Since events 1.20 the server tells the velocity the push starts from.
        Vector velocity =
                NativeProps.hasEvents20() ? a.from().toVector() : a.entity().getVelocity();
        Vector after = velocity.clone().add(push);
        List<Event> events = new ArrayList<>();
        io.papermc.paper.event.entity.EntityKnockbackEvent paper = null;
        org.bukkit.event.entity.EntityKnockbackEvent bukkit = null;
        if (a.other() != null && a.entity() instanceof LivingEntity l) {
            if (EventStates.listens(
                    com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent.class,
                    io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent.class,
                    io.papermc.paper.event.entity.EntityKnockbackEvent.class)) {
                paper = new com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent(
                        l,
                        a.other(),
                        io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.ENTITY_ATTACK,
                        strength,
                        push.clone());
            }
            if (EventStates.listens(
                    org.bukkit.event.entity.EntityKnockbackByEntityEvent.class,
                    org.bukkit.event.entity.EntityKnockbackEvent.class)) {
                bukkit = new org.bukkit.event.entity.EntityKnockbackByEntityEvent(
                        l,
                        a.other(),
                        org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause.ENTITY_ATTACK,
                        strength,
                        push.clone(),
                        after.clone());
            }
        } else {
            io.papermc.paper.event.entity.EntityKnockbackEvent.Cause cause =
                    a.cause() == SoulEvents.knockback_cause.DAMAGE
                            ? io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.DAMAGE
                            : io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.UNKNOWN;
            if (Events.listens(io.papermc.paper.event.entity.EntityKnockbackEvent.class)) {
                paper = new io.papermc.paper.event.entity.EntityKnockbackEvent(a.entity(), cause, push.clone());
            }
            if (Events.listens(org.bukkit.event.entity.EntityKnockbackEvent.class)
                    && a.entity() instanceof LivingEntity l) {
                bukkit = new org.bukkit.event.entity.EntityKnockbackEvent(
                        l,
                        org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause.DAMAGE,
                        strength,
                        push.clone(),
                        after.clone());
            }
        }
        // Bukkit's event first, then Paper's (as Paper fires them).
        if (bukkit != null) {
            events.add(bukkit);
        }
        if (paper != null) {
            events.add(paper);
        }
        if (events.isEmpty()) {
            return null;
        }
        io.papermc.paper.event.entity.EntityKnockbackEvent p = paper;
        org.bukkit.event.entity.EntityKnockbackEvent b = bukkit;
        return new EventStates.Fire(a.e(), events, () -> {
            Vector v = p != null ? p.getKnockback() : push;
            if (b != null && !b.getFinalKnockback().equals(after)) {
                v = b.getFinalKnockback().clone().subtract(velocity);
            }
            a.to(v);
        });
    }

    private static Events.State removed(ActionEvents.A a) {
        if (a.cause() == SoulEvents.remove_cause.PLUGIN && ApiEvents.removedNow(a.entity())) {
            return null;
        }
        boolean again = VEntityBody.removedByPlugin(a.entity());
        if (!again) {
            VEntityBody.removed(a.entity(), a.cause());
        }
        List<Event> events = new ArrayList<>();
        if (!again && Events.listens(EntityRemoveFromWorldEvent.class)) {
            events.add(new EntityRemoveFromWorldEvent(a.entity(), a.entity().getWorld()));
        }
        // Paper's ArmorStand.kill removes the stand without a cause: no EntityRemoveEvent.
        boolean standKilled =
                a.cause() == SoulEvents.remove_cause.DEATH && a.entity() instanceof org.bukkit.entity.ArmorStand;
        // Paper removes a player (quit, world change) without an EntityRemoveEvent.
        // (a quitting player's entity may already answer as a plain entity of type PLAYER).
        boolean player = a.entity() instanceof org.bukkit.entity.Player
                || a.entity().getType() == org.bukkit.entity.EntityType.PLAYER;
        if (!standKilled && !player && Events.listens(EntityRemoveEvent.class)) {
            EntityRemoveEvent.Cause cause = switch (a.cause()) {
                case SoulEvents.remove_cause.DEATH -> EntityRemoveEvent.Cause.DEATH;
                case SoulEvents.remove_cause.DESPAWN -> EntityRemoveEvent.Cause.DESPAWN;
                case SoulEvents.remove_cause.DROP -> EntityRemoveEvent.Cause.DROP;
                case SoulEvents.remove_cause.ENTER_BLOCK -> EntityRemoveEvent.Cause.ENTER_BLOCK;
                case SoulEvents.remove_cause.EXPLODE -> EntityRemoveEvent.Cause.EXPLODE;
                case SoulEvents.remove_cause.HIT -> EntityRemoveEvent.Cause.HIT;
                case SoulEvents.remove_cause.MERGE -> EntityRemoveEvent.Cause.MERGE;
                case SoulEvents.remove_cause.OUT_OF_WORLD -> EntityRemoveEvent.Cause.OUT_OF_WORLD;
                case SoulEvents.remove_cause.PICKUP -> EntityRemoveEvent.Cause.PICKUP;
                case SoulEvents.remove_cause.PLUGIN -> EntityRemoveEvent.Cause.PLUGIN;
                case SoulEvents.remove_cause.TRANSFORMATION -> EntityRemoveEvent.Cause.TRANSFORMATION;
                case SoulEvents.remove_cause.UNLOAD -> EntityRemoveEvent.Cause.UNLOAD;
                case SoulEvents.remove_cause.PLAYER_QUIT -> EntityRemoveEvent.Cause.PLAYER_QUIT;
                default -> EntityRemoveEvent.Cause.DISCARD;
            };
            events.add(new EntityRemoveEvent(a.entity(), cause));
        }
        return events.isEmpty() ? null : new EventStates.Fire(a.e(), events, null);
    }

    private static Events.State dragon(ActionEvents.A a) {
        if (!Events.listens(EnderDragonChangePhaseEvent.class) || !(a.entity() instanceof EnderDragon d)) {
            return null;
        }
        EnderDragon.Phase[] phases = EnderDragon.Phase.values();
        int now = a.value();
        int before = a.extra();
        EnderDragonChangePhaseEvent ev = new EnderDragonChangePhaseEvent(
                d,
                before >= 0 && before < phases.length ? phases[before] : null,
                phases[Math.clamp(now, 0, phases.length - 1)]);
        return EventStates.Fire.of(a.e(), ev, () -> a.value(ev.getNewPhase().ordinal()));
    }

    private static Events.State escape(ActionEvents.A a) {
        if (!Events.listens(EndermanEscapeEvent.class) || !(a.entity() instanceof Enderman m)) {
            return null;
        }
        EndermanEscapeEvent.Reason reason = switch (a.cause()) {
            case SoulEvents.escape_reason.INDIRECT -> EndermanEscapeEvent.Reason.INDIRECT;
            case SoulEvents.escape_reason.CRITICAL_HIT -> EndermanEscapeEvent.Reason.CRITICAL_HIT;
            case SoulEvents.escape_reason.STARE -> EndermanEscapeEvent.Reason.STARE;
            case SoulEvents.escape_reason.DROWN -> EndermanEscapeEvent.Reason.DROWN;
            default -> EndermanEscapeEvent.Reason.RUNAWAY;
        };
        return EventStates.Fire.of(a.e(), new EndermanEscapeEvent(m, reason));
    }

    private static Events.State hatch(ActionEvents.A a) {
        if (!Events.listens(ThrownEggHatchEvent.class) || !(a.entity() instanceof Egg egg)) {
            return null;
        }
        String type = a.key();
        NamespacedKey key = type == null ? null : NamespacedKey.fromString(type);
        EntityType hatched = key == null ? null : org.bukkit.Registry.ENTITY_TYPE.get(key);
        ThrownEggHatchEvent ev = new ThrownEggHatchEvent(
                egg, (a.flags() & 1) != 0, (byte) a.value(), hatched == null ? EntityType.CHICKEN : hatched);
        return EventStates.Fire.of(a.e(), ev, () -> {
            a.value(ev.getNumHatches());
            a.flags(ev.isHatching());
        });
    }

    /** Paper's lightning events of a conversion ({@code ENTITY_TRANSFORM} with {@code LIGHTNING}). */
    static Event zap(Entity from, Entity to) {
        if (from instanceof org.bukkit.entity.Pig pig
                && to instanceof org.bukkit.entity.PigZombie z
                && Events.listens(org.bukkit.event.entity.PigZapEvent.class)) {
            return new org.bukkit.event.entity.PigZapEvent(pig, null, z);
        }
        if (Events.listens(com.destroystokyo.paper.event.entity.EntityZapEvent.class)) {
            return new com.destroystokyo.paper.event.entity.EntityZapEvent(from, null, to);
        }
        return null;
    }
}
