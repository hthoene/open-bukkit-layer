// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.destroystokyo.paper.event.entity.EntityJumpEvent;
import com.destroystokyo.paper.event.entity.EntityPathfindEvent;
import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEvents;
import com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent;
import com.destroystokyo.paper.event.entity.PlayerNaturallySpawnCreaturesEvent;
import com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent;
import com.destroystokyo.paper.event.entity.SlimePathfindEvent;
import com.destroystokyo.paper.event.entity.SlimeSwimEvent;
import com.destroystokyo.paper.event.entity.SlimeTargetLivingEntityEvent;
import com.destroystokyo.paper.event.entity.SlimeWanderEvent;
import io.papermc.paper.event.entity.EntityAttemptSpinAttackEvent;
import io.papermc.paper.event.entity.EntityCollideWithEntityEvent;
import io.papermc.paper.event.entity.EntityInsideBlockEvent;
import io.papermc.paper.event.entity.EntityEffectTickEvent;
import io.papermc.paper.event.entity.EntityMoveEvent;
import io.papermc.paper.event.packet.ClientTickEndEvent;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import io.papermc.paper.event.player.PlayerFailMoveEvent;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.AbstractCubeMob;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.potion.PotionEffectType;

import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * The actions of soulshale.events 2.16 → Paper events: the frequent ones of players' clients
 * and mobs' ticks (each its own native kind, so a plugin that listens to one does not make the
 * server build the others) and the player velocity and failed moves ({@code GAMEPLAY_ACTION}).
 */
final class TickActionEvents {
    private TickActionEvents() {}

    /** Events 2.22: its actions and their own kinds. */
    static final int ENDERMAN_ATTACK_PLAYER = SsEvents.gameplay_action.ENDERMAN_ATTACK_PLAYER;
    static final int SPIN_ATTACK = SsEvents.gameplay_action.SPIN_ATTACK;
    static final int INSIDE_BLOCK = SsEvents.gameplay_action.INSIDE_BLOCK;
    static final int KIND_ENDERMAN_ATTACK_PLAYER = SsEvents.event.ENDERMAN_ATTACK_PLAYER;
    static final int KIND_ENTITY_INSIDE_BLOCK = SsEvents.event.ENTITY_INSIDE_BLOCK;
    /** Events 2.23: the slime pathfinder events and the players' natural spawn radius. */
    static final int SLIME_SWIM = SsEvents.gameplay_action.SLIME_SWIM;
    static final int SLIME_TARGET = SsEvents.gameplay_action.SLIME_TARGET;
    static final int SLIME_WANDER = SsEvents.gameplay_action.SLIME_WANDER;
    static final int SLIME_CHANGE_DIRECTION = SsEvents.gameplay_action.SLIME_CHANGE_DIRECTION;
    static final int PLAYER_NATURAL_SPAWN = SsEvents.gameplay_action.PLAYER_NATURAL_SPAWN;
    static final int ENTITY_INTERACT = SsEvents.gameplay_action.ENTITY_INTERACT;
    static final int KIND_SLIME_PATHFIND = SsEvents.event.SLIME_PATHFIND;
    static final int KIND_PLAYER_NATURAL_SPAWN = SsEvents.event.PLAYER_NATURAL_SPAWN;

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(ClientTickEndEvent.class, SsEvents.event.CLIENT_TICK_END);
        m.put(EntityMoveEvent.class, SsEvents.event.ENTITY_MOVE);
        m.put(PlayerChunkLoadEvent.class, SsEvents.event.PLAYER_CHUNK_SEND);
        m.put(PlayerChunkUnloadEvent.class, SsEvents.event.PLAYER_CHUNK_SEND);
        m.put(EntityCollideWithEntityEvent.class, SsEvents.event.ENTITY_COLLIDE);
        m.put(EntityEffectTickEvent.class, SsEvents.event.ENTITY_EFFECT_TICK);
        m.put(EntityJumpEvent.class, SsEvents.event.ENTITY_JUMP);
        m.put(EntityPathfindEvent.class, SsEvents.event.ENTITY_PATHFIND);
        m.put(PlayerVelocityEvent.class, SsEvents.event.GAMEPLAY_ACTION);
        m.put(PlayerFailMoveEvent.class, SsEvents.event.GAMEPLAY_ACTION);
        if (NativeProps.hasEvents22()) {
            m.put(EndermanAttackPlayerEvent.class, KIND_ENDERMAN_ATTACK_PLAYER);
            m.put(EntityInsideBlockEvent.class, KIND_ENTITY_INSIDE_BLOCK);
            m.put(EntityAttemptSpinAttackEvent.class, SsEvents.event.GAMEPLAY_ACTION);
        }
        if (NativeProps.hasEvents23()) {
            m.put(SlimePathfindEvent.class, KIND_SLIME_PATHFIND);
            m.put(SlimeSwimEvent.class, KIND_SLIME_PATHFIND);
            m.put(SlimeTargetLivingEntityEvent.class, KIND_SLIME_PATHFIND);
            m.put(SlimeWanderEvent.class, KIND_SLIME_PATHFIND);
            m.put(SlimeChangeDirectionEvent.class, KIND_SLIME_PATHFIND);
            m.put(PlayerNaturallySpawnCreaturesEvent.class, KIND_PLAYER_NATURAL_SPAWN);
            m.put(EntityInteractEvent.class, SsEvents.event.GAMEPLAY_ACTION);
        }
    }

    /** The event of one of these actions; null when nobody listens or it does not fit. */
    static Events.State create(int action, ActionEvents.A a) {
        return switch (action) {
            case SsEvents.gameplay_action.CLIENT_TICK_END -> a.entity() instanceof Player p
                    && Events.listens(ClientTickEndEvent.class) ? EventStates.Fire.of(a.e(), new ClientTickEndEvent(p)) : null;
            case SsEvents.gameplay_action.ENTITY_MOVE -> move(a);
            case SsEvents.gameplay_action.PLAYER_CHUNK_LOAD, SsEvents.gameplay_action.PLAYER_CHUNK_UNLOAD -> chunk(action, a);
            case SsEvents.gameplay_action.ENTITY_COLLIDE -> a.other() != null
                    && Events.listens(EntityCollideWithEntityEvent.class)
                    ? EventStates.Fire.of(a.e(), new EntityCollideWithEntityEvent(a.entity(), a.other())) : null;
            case SsEvents.gameplay_action.EFFECT_TICK -> effectTick(a);
            case SsEvents.gameplay_action.ENTITY_JUMP -> a.entity() instanceof LivingEntity l
                    && Events.listens(EntityJumpEvent.class) ? EventStates.Fire.of(a.e(), new EntityJumpEvent(l)) : null;
            case SsEvents.gameplay_action.ENTITY_PATHFIND -> {
                if (!Events.listens(EntityPathfindEvent.class) || a.block() == null) {
                    yield null;
                }
                yield EventStates.Fire.of(a.e(), new EntityPathfindEvent(a.entity(), a.block().getLocation(), a.other()));
            }
            case SsEvents.gameplay_action.PLAYER_VELOCITY -> {
                if (!Events.listens(PlayerVelocityEvent.class) || !(a.entity() instanceof Player p) || ApiEvents.killing(p)) {
                    yield null;
                }
                PlayerVelocityEvent ev = new PlayerVelocityEvent(p, a.vector());
                yield EventStates.Fire.of(a.e(), ev, () -> a.to(ev.getVelocity()));
            }
            case SsEvents.gameplay_action.FAIL_MOVE -> failMove(a);
            case ENDERMAN_ATTACK_PLAYER -> a.entity() instanceof Enderman e && a.other() instanceof Player p
                    && Events.listens(EndermanAttackPlayerEvent.class)
                    ? EventStates.Fire.of(a.e(), new EndermanAttackPlayerEvent(e, p)) : null;
            case SPIN_ATTACK -> a.entity() instanceof LivingEntity l && a.other() instanceof LivingEntity target
                    && Events.listens(EntityAttemptSpinAttackEvent.class)
                    ? EventStates.Fire.of(a.e(), new EntityAttemptSpinAttackEvent(l, target)) : null;
            case INSIDE_BLOCK -> a.block() != null && Events.listens(EntityInsideBlockEvent.class)
                    ? EventStates.Fire.of(a.e(), new EntityInsideBlockEvent(a.entity(), a.block())) : null;
            case SLIME_SWIM, SLIME_TARGET, SLIME_WANDER, SLIME_CHANGE_DIRECTION -> slime(action, a);
            case ENTITY_INTERACT -> a.block() != null && Events.listens(EntityInteractEvent.class)
                    ? EventStates.Fire.of(a.e(), new EntityInteractEvent(a.entity(), a.block())) : null;
            case PLAYER_NATURAL_SPAWN -> {
                if (!(a.entity() instanceof Player p) || !Events.listens(PlayerNaturallySpawnCreaturesEvent.class)) {
                    yield null;
                }
                PlayerNaturallySpawnCreaturesEvent ev = new PlayerNaturallySpawnCreaturesEvent(p, (byte) a.value());
                yield EventStates.Fire.of(a.e(), ev, () -> a.value(ev.getSpawnRadius()));
            }
            default -> null;
        };
    }

    /** Paper's slime pathfinder events of a slime, magma cube or sulfur cube. */
    private static Events.State slime(int action, ActionEvents.A a) {
        if (!(a.entity() instanceof AbstractCubeMob cube)) {
            return null;
        }
        return switch (action) {
            case SLIME_SWIM -> Events.listens(SlimeSwimEvent.class)
                    ? EventStates.Fire.of(a.e(), new SlimeSwimEvent(cube)) : null;
            case SLIME_TARGET -> a.other() instanceof LivingEntity target && Events.listens(SlimeTargetLivingEntityEvent.class)
                    ? EventStates.Fire.of(a.e(), new SlimeTargetLivingEntityEvent(cube, target)) : null;
            case SLIME_WANDER -> Events.listens(SlimeWanderEvent.class)
                    ? EventStates.Fire.of(a.e(), new SlimeWanderEvent(cube)) : null;
            default -> {
                if (!Events.listens(SlimeChangeDirectionEvent.class)) {
                    yield null;
                }
                SlimeChangeDirectionEvent ev = new SlimeChangeDirectionEvent(cube, (float) a.amount());
                yield EventStates.Fire.of(a.e(), ev, () -> a.amount(ev.getNewYaw()));
            }
        };
    }

    private static Events.State move(ActionEvents.A a) {
        if (!Events.listens(EntityMoveEvent.class) || !(a.entity() instanceof LivingEntity l)) {
            return null;
        }
        Location to = a.to();
        EntityMoveEvent ev = new EntityMoveEvent(l, a.from(), to.clone());
        return EventStates.Fire.of(a.e(), ev, () -> Events.writeLocation(a.e(), SsEvents.ActionEvent.to, ev.getTo()));
    }

    private static Events.State chunk(int action, ActionEvents.A a) {
        if (!(a.entity() instanceof Player p)) {
            return null;
        }
        long pos = SsEvents.ActionEvent.pos;
        org.bukkit.Chunk chunk = p.getWorld().getChunkAt(a.e().get(JAVA_INT, pos + SsCore.BlockPos.x),
                a.e().get(JAVA_INT, pos + SsCore.BlockPos.z));
        if (action == SsEvents.gameplay_action.PLAYER_CHUNK_LOAD) {
            return Events.listens(PlayerChunkLoadEvent.class)
                    ? EventStates.Fire.of(a.e(), new PlayerChunkLoadEvent(chunk, p)) : null;
        }
        return Events.listens(PlayerChunkUnloadEvent.class)
                ? EventStates.Fire.of(a.e(), new PlayerChunkUnloadEvent(chunk, p)) : null;
    }

    private static Events.State effectTick(ActionEvents.A a) {
        if (!Events.listens(EntityEffectTickEvent.class) || !(a.entity() instanceof LivingEntity l)) {
            return null;
        }
        String name = a.key();
        NamespacedKey key = name == null ? null : NamespacedKey.fromString(name);
        PotionEffectType type = key == null ? null : org.bukkit.Registry.EFFECT.get(key);
        return type == null ? null : EventStates.Fire.of(a.e(), new EntityEffectTickEvent(l, type, a.value()));
    }

    private static Events.State failMove(ActionEvents.A a) {
        if (!Events.listens(PlayerFailMoveEvent.class) || !(a.entity() instanceof Player p)) {
            return null;
        }
        PlayerFailMoveEvent.FailReason reason = a.cause() == 1 ? PlayerFailMoveEvent.FailReason.MOVED_WRONGLY
                : PlayerFailMoveEvent.FailReason.MOVED_TOO_QUICKLY;
        int flags = a.flags();
        PlayerFailMoveEvent ev = new PlayerFailMoveEvent(p, reason, (flags & 1) != 0, (flags & 2) != 0, a.from(), a.to());
        return EventStates.Fire.of(a.e(), ev, () -> a.e().set(JAVA_INT, SsEvents.ActionEvent.flags,
                (ev.isAllowed() ? 1 : 0) | (ev.getLogWarning() ? 2 : 0)));
    }
}
