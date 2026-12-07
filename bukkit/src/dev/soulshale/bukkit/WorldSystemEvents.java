// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsEvents;
import io.papermc.paper.event.entity.EntityPortalReadyEvent;
import io.papermc.paper.event.player.PlayerAdvancementCriterionRevokeEvent;
import io.papermc.paper.event.player.PlayerAdvancementRevokeEvent;
import io.papermc.paper.event.world.WorldDifficultyChangeEvent;
import io.papermc.paper.event.world.WorldGameRuleChangeEvent;
import io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent;
import io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent;
import io.papermc.paper.event.world.border.WorldBorderCenterChangeEvent;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Difficulty;
import org.bukkit.GameEvent;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.PortalType;
import org.bukkit.Raid;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.advancement.Advancement;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.Player;
import org.bukkit.entity.Raider;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityPortalEnterEvent;
import org.bukkit.event.entity.EntityPortalExitEvent;
import org.bukkit.event.raid.RaidFinishEvent;
import org.bukkit.event.raid.RaidSpawnWaveEvent;
import org.bukkit.event.raid.RaidStopEvent;
import org.bukkit.event.raid.RaidTriggerEvent;
import org.bukkit.event.weather.LightningStrikeEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.event.world.SpawnChangeEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import static dev.soulshale.bukkit.Events.str;
import static dev.soulshale.bukkit.Events.uuid;
import static dev.soulshale.bukkit.WorldEvents.block;
import static dev.soulshale.bukkit.WorldEvents.pos;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Native world events of ABI 1.2 → Bukkit and Paper events: game events, loot, spawn point,
 * difficulty, game rules, the world border, lightning, raids, advancement criteria and
 * portals.
 */
final class WorldSystemEvents {
    private WorldSystemEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(GenericGameEvent.class, SsEvents.event.GENERIC_GAME_EVENT);
        m.put(LootGenerateEvent.class, SsEvents.event.LOOT_GENERATE);
        m.put(SpawnChangeEvent.class, SsEvents.event.SPAWN_CHANGE);
        m.put(WorldDifficultyChangeEvent.class, SsEvents.event.DIFFICULTY_CHANGE);
        m.put(WorldGameRuleChangeEvent.class, SsEvents.event.GAME_RULE_CHANGE);
        m.put(WorldBorderBoundsChangeEvent.class, SsEvents.event.BORDER_SIZE_CHANGE);
        m.put(WorldBorderBoundsChangeFinishEvent.class, SsEvents.event.BORDER_SIZE_FINISH);
        m.put(WorldBorderCenterChangeEvent.class, SsEvents.event.BORDER_CENTER_CHANGE);
        m.put(LightningStrikeEvent.class, SsEvents.event.LIGHTNING_STRIKE);
        m.put(RaidTriggerEvent.class, SsEvents.event.RAID_TRIGGER);
        m.put(RaidSpawnWaveEvent.class, SsEvents.event.RAID_SPAWN_WAVE);
        m.put(RaidFinishEvent.class, SsEvents.event.RAID_FINISH);
        m.put(RaidStopEvent.class, SsEvents.event.RAID_STOP);
        m.put(PlayerAdvancementCriterionRevokeEvent.class, SsEvents.event.PLAYER_ADVANCEMENT_CRITERION_REVOKE);
        m.put(PlayerAdvancementRevokeEvent.class, SsEvents.event.PLAYER_ADVANCEMENT_REVOKE);
        m.put(EntityPortalEnterEvent.class, SsEvents.event.ENTITY_PORTAL_ENTER);
        m.put(EntityPortalReadyEvent.class, SsEvents.event.ENTITY_PORTAL_READY);
        m.put(EntityPortalExitEvent.class, SsEvents.event.ENTITY_PORTAL_EXIT);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.GENERIC_GAME_EVENT -> gameEvent(h.reinterpret(SsEvents.GameSignalEvent.SIZE));
            case SsEvents.event.LOOT_GENERATE -> loot(h.reinterpret(SsEvents.LootEvent.SIZE));
            case SsEvents.event.SPAWN_CHANGE -> spawn(h.reinterpret(SsEvents.SpawnChangeEvent.SIZE));
            case SsEvents.event.DIFFICULTY_CHANGE -> difficulty(h.reinterpret(SsEvents.DifficultyEvent.SIZE));
            case SsEvents.event.GAME_RULE_CHANGE -> gameRule(h.reinterpret(SsEvents.GameRuleEvent.SIZE));
            case SsEvents.event.BORDER_SIZE_CHANGE, SsEvents.event.BORDER_SIZE_FINISH, SsEvents.event.BORDER_CENTER_CHANGE ->
                    border(kind, h.reinterpret(SsEvents.BorderEvent.SIZE));
            case SsEvents.event.LIGHTNING_STRIKE -> lightning(h.reinterpret(SsEvents.LightningEvent.SIZE));
            case SsEvents.event.RAID_TRIGGER, SsEvents.event.RAID_SPAWN_WAVE, SsEvents.event.RAID_FINISH,
                    SsEvents.event.RAID_STOP -> raid(kind, h.reinterpret(SsEvents.RaidEvent.SIZE));
            case SsEvents.event.PLAYER_ADVANCEMENT_CRITERION_REVOKE ->
                    criterion(h.reinterpret(SsEvents.AdvancementCriterionEvent.SIZE));
            case SsEvents.event.PLAYER_ADVANCEMENT_REVOKE -> revoke(h.reinterpret(SsEvents.AdvancementEvent.SIZE));
            case SsEvents.event.ENTITY_PORTAL_ENTER, SsEvents.event.ENTITY_PORTAL_READY, SsEvents.event.ENTITY_PORTAL_EXIT ->
                    portal(kind, h.reinterpret(SsEvents.PortalEvent.SIZE));
            default -> null;
        };
    }

    private static Location vec(World w, MemorySegment e, long offset) {
        return new Location(w, e.get(JAVA_DOUBLE, offset + dev.soulshale.jvm.abi.SsCore.Vec3.x),
                e.get(JAVA_DOUBLE, offset + dev.soulshale.jvm.abi.SsCore.Vec3.y),
                e.get(JAVA_DOUBLE, offset + dev.soulshale.jvm.abi.SsCore.Vec3.z));
    }

    private static Events.State gameEvent(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.GameSignalEvent.world);
        if (w == null || !Events.listens(GenericGameEvent.class)) {
            return null;
        }
        GameEvent ge = BlockSystemEvents.gameEvent(e, SsEvents.GameSignalEvent.event);
        if (ge == null) {
            return null;
        }
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.GameSignalEvent.entity), null);
        var event = new GenericGameEvent(ge, vec(w, e, SsEvents.GameSignalEvent.at), entity,
                e.get(JAVA_INT, SsEvents.GameSignalEvent.radius), false);
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SsEvents.GameSignalEvent.radius, event.getRadius()));
    }

    private static Events.State loot(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.LootEvent.world);
        if (w == null || !Events.listens(LootGenerateEvent.class)) {
            return null;
        }
        int[] p = pos(e, SsEvents.LootEvent.pos);
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.LootEvent.entity), null);
        Player player = Layer.server.players.get(uuid(e, SsEvents.LootEvent.player));
        InventoryHolder holder = entity instanceof InventoryHolder h ? h
                : block(w, p).getState() instanceof InventoryHolder h ? h : null;
        Location at = entity != null ? entity.getLocation() : new Location(w, p[0] + 0.5, p[1] + 0.5, p[2] + 0.5);
        var context = new org.bukkit.loot.LootContext.Builder(at).lootedEntity(player).build();
        List<ItemStack> loot = WorldEvents.stacks(e, SsEvents.LootEvent.drops);
        List<ItemStack> before = BlockSystemEvents.copy(loot);
        var event = new LootGenerateEvent(w, player, holder,
                BlockSystemEvents.lootTable(str(e, SsEvents.LootEvent.loot_table)), context, loot, false);
        return EventStates.Fire.of(e, event, () -> {
            if (!event.getLoot().equals(before)) {
                WorldEvents.setStacks(e.get(ADDRESS, SsEvents.LootEvent.drops_out), event.getLoot());
            }
        });
    }

    private static Events.State spawn(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.SpawnChangeEvent.world);
        if (w == null || !Events.listens(SpawnChangeEvent.class)) {
            return null;
        }
        Location from = Events.location(e, SsEvents.SpawnChangeEvent.from);
        from.setWorld(w);
        return EventStates.Fire.of(e, new SpawnChangeEvent(w, from));
    }

    private static Events.State difficulty(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.DifficultyEvent.world);
        if (w == null || !Events.listens(WorldDifficultyChangeEvent.class)) {
            return null;
        }
        @SuppressWarnings("deprecation")
        Difficulty d = Difficulty.getByValue(e.get(JAVA_INT, SsEvents.DifficultyEvent.difficulty));
        io.papermc.paper.command.brigadier.CommandSourceStack source = null;
        if (NativeProps.hasEventCauses() && e.get(JAVA_INT, SsEvents.DifficultyEvent.by_command) != 0) {
            org.bukkit.entity.Player p = Layer.server.getPlayer(Events.uuid(e, SsEvents.DifficultyEvent.player));
            source = PaperCommands.Source.of(p != null ? p : Layer.server.getConsoleSender());
        }
        return EventStates.Fire.of(e, new WorldDifficultyChangeEvent(w, source, d));
    }

    private static Events.State gameRule(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.GameRuleEvent.world);
        if (w == null || !Events.listens(WorldGameRuleChangeEvent.class)) {
            return null;
        }
        String name = str(e, SsEvents.GameRuleEvent.rule);
        NamespacedKey key = NamespacedKey.fromString(name);
        GameRule<?> rule = key == null ? null : Registry.GAME_RULE.get(key);
        if (rule == null) {
            return null;
        }
        Player player = Layer.server.players.get(uuid(e, SsEvents.GameRuleEvent.player));
        CommandSender sender = player != null ? player : Layer.server.getConsoleSender();
        String value = str(e, SsEvents.GameRuleEvent.value);
        var event = new WorldGameRuleChangeEvent(w, sender, rule, value);
        return EventStates.Fire.of(e, event, () -> {
            if (!value.equals(event.getValue())) {
                Events.setText(e.get(ADDRESS, SsEvents.GameRuleEvent.value_out), event.getValue(),
                        dev.soulshale.jvm.abi.SsCore.text_format.PLAIN);
            }
        });
    }

    private static Events.State border(int kind, MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.BorderEvent.world);
        Class<? extends Event> type = switch (kind) {
            case SsEvents.event.BORDER_SIZE_CHANGE -> WorldBorderBoundsChangeEvent.class;
            case SsEvents.event.BORDER_SIZE_FINISH -> WorldBorderBoundsChangeFinishEvent.class;
            default -> WorldBorderCenterChangeEvent.class;
        };
        if (w == null || !Events.listens(type)) {
            return null;
        }
        var wb = w.getWorldBorder();
        double oldSize = e.get(JAVA_DOUBLE, SsEvents.BorderEvent.old_size);
        double newSize = e.get(JAVA_DOUBLE, SsEvents.BorderEvent.new_size);
        long duration = e.get(JAVA_LONG, SsEvents.BorderEvent.duration);
        if (kind == SsEvents.event.BORDER_SIZE_CHANGE) {
            var event = new WorldBorderBoundsChangeEvent(w, wb, duration > 0
                    ? WorldBorderBoundsChangeEvent.Type.STARTED_MOVE : WorldBorderBoundsChangeEvent.Type.INSTANT_MOVE,
                    oldSize, newSize, duration);
            return EventStates.Fire.of(e, event, () -> {
                e.set(JAVA_DOUBLE, SsEvents.BorderEvent.new_size, event.getNewSize());
                e.set(JAVA_LONG, SsEvents.BorderEvent.duration, event.getDurationTicks());
            });
        }
        if (kind == SsEvents.event.BORDER_SIZE_FINISH) {
            return EventStates.Fire.of(e, new WorldBorderBoundsChangeFinishEvent(w, wb, oldSize, newSize, 0));
        }
        Location from = new Location(w, e.get(JAVA_DOUBLE, SsEvents.BorderEvent.old_x), 0,
                e.get(JAVA_DOUBLE, SsEvents.BorderEvent.old_z));
        Location to = new Location(w, e.get(JAVA_DOUBLE, SsEvents.BorderEvent.new_x), 0,
                e.get(JAVA_DOUBLE, SsEvents.BorderEvent.new_z));
        var event = new WorldBorderCenterChangeEvent(w, wb, from, to);
        return EventStates.Fire.of(e, event, () -> {
            e.set(JAVA_DOUBLE, SsEvents.BorderEvent.new_x, event.getNewCenter().getX());
            e.set(JAVA_DOUBLE, SsEvents.BorderEvent.new_z, event.getNewCenter().getZ());
        });
    }

    private static Events.State lightning(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.LightningEvent.world);
        if (w == null || !Events.listens(LightningStrikeEvent.class)) {
            return null;
        }
        // The bolt is not in the world yet: a handle of its type and place stands for it.
        UUID id = uuid(e, SsEvents.LightningEvent.bolt);
        Location at = new Location(w, e.get(JAVA_DOUBLE, SsEvents.LightningEvent.pos + dev.soulshale.jvm.abi.SsCore.Vec3.x),
                e.get(JAVA_DOUBLE, SsEvents.LightningEvent.pos + dev.soulshale.jvm.abi.SsCore.Vec3.y),
                e.get(JAVA_DOUBLE, SsEvents.LightningEvent.pos + dev.soulshale.jvm.abi.SsCore.Vec3.z));
        if (!(VEntity.pending(w, id.equals(WorldEvents.NIL) ? UUID.randomUUID() : id, EntityType.LIGHTNING_BOLT, at)
                instanceof LightningStrike bolt)) {
            return null;
        }
        var cause = switch (e.get(JAVA_INT, SsEvents.LightningEvent.cause)) {
            case SsEvents.lightning_cause.WEATHER -> LightningStrikeEvent.Cause.WEATHER;
            case SsEvents.lightning_cause.TRIDENT -> LightningStrikeEvent.Cause.TRIDENT;
            case SsEvents.lightning_cause.COMMAND -> LightningStrikeEvent.Cause.COMMAND;
            case SsEvents.lightning_cause.TRAP -> LightningStrikeEvent.Cause.TRAP;
            case SsEvents.lightning_cause.CUSTOM -> LightningStrikeEvent.Cause.CUSTOM;
            default -> LightningStrikeEvent.Cause.UNKNOWN;
        };
        return EventStates.Fire.of(e, new LightningStrikeEvent(w, bolt, cause));
    }

    private static Events.State raid(int kind, MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.RaidEvent.world);
        Class<? extends Event> type = switch (kind) {
            case SsEvents.event.RAID_TRIGGER -> RaidTriggerEvent.class;
            case SsEvents.event.RAID_SPAWN_WAVE -> RaidSpawnWaveEvent.class;
            case SsEvents.event.RAID_FINISH -> RaidFinishEvent.class;
            default -> RaidStopEvent.class;
        };
        if (w == null || !Events.listens(type)) {
            return null;
        }
        Raid raid = VRaid.byId(w, e.get(JAVA_INT, SsEvents.RaidEvent.raid));
        if (raid == null) {
            return null;
        }
        List<Entity> entities = new ArrayList<>();
        int n = WorldEvents.count(e, SsEvents.RaidEvent.entities);
        MemorySegment ids = WorldEvents.items(e, SsEvents.RaidEvent.entities, 16);
        for (int i = 0; i < n; i++) {
            Entity en = WorldEvents.entity(w, uuid(ids, i * 16L), null);
            if (en != null) {
                entities.add(en);
            }
        }
        Event event = switch (kind) {
            case SsEvents.event.RAID_TRIGGER -> {
                Player player = Layer.server.players.get(uuid(e, SsEvents.RaidEvent.player));
                yield player == null ? null : new RaidTriggerEvent(raid, w, player);
            }
            case SsEvents.event.RAID_SPAWN_WAVE -> {
                List<Raider> raiders = new ArrayList<>();
                entities.forEach(en -> {
                    if (en instanceof Raider r) {
                        raiders.add(r);
                    }
                });
                Raider leader = WorldEvents.entity(w, uuid(e, SsEvents.RaidEvent.leader), null) instanceof Raider r ? r : null;
                yield new RaidSpawnWaveEvent(raid, w, leader, raiders);
            }
            case SsEvents.event.RAID_FINISH -> {
                List<Player> heroes = new ArrayList<>();
                entities.forEach(en -> {
                    if (en instanceof Player p) {
                        heroes.add(p);
                    }
                });
                yield new RaidFinishEvent(raid, w, heroes);
            }
            default -> new RaidStopEvent(raid, w, switch (e.get(JAVA_INT, SsEvents.RaidEvent.reason)) {
                case SsEvents.raid_stop_reason.PEACE -> RaidStopEvent.Reason.PEACE;
                case SsEvents.raid_stop_reason.TIMEOUT -> RaidStopEvent.Reason.TIMEOUT;
                case SsEvents.raid_stop_reason.UNSPAWNABLE -> RaidStopEvent.Reason.UNSPAWNABLE;
                case SsEvents.raid_stop_reason.NOT_IN_VILLAGE -> RaidStopEvent.Reason.NOT_IN_VILLAGE;
                default -> RaidStopEvent.Reason.FINISHED;
            });
        };
        return EventStates.Fire.of(e, event);
    }

    private static Advancement advancement(String id) {
        NamespacedKey key = NamespacedKey.fromString(id);
        return key == null ? null : Layer.server.getAdvancement(key);
    }

    private static Events.State criterion(MemorySegment e) {
        if (!Events.listens(PlayerAdvancementCriterionRevokeEvent.class)) {
            return null;
        }
        Player player = Layer.server.players.get(uuid(e, SsEvents.AdvancementCriterionEvent.player));
        Advancement advancement = advancement(str(e, SsEvents.AdvancementCriterionEvent.advancement));
        if (player == null || advancement == null) {
            return null;
        }
        String criterion = str(e, SsEvents.AdvancementCriterionEvent.criterion);
        return EventStates.Fire.of(e, new PlayerAdvancementCriterionRevokeEvent(player, advancement, criterion));
    }

    private static Events.State revoke(MemorySegment e) {
        if (!Events.listens(PlayerAdvancementRevokeEvent.class)) {
            return null;
        }
        Player player = Layer.server.players.get(uuid(e, SsEvents.AdvancementEvent.player));
        Advancement advancement = advancement(str(e, SsEvents.AdvancementEvent.advancement));
        return player == null || advancement == null ? null
                : EventStates.Fire.of(e, new PlayerAdvancementRevokeEvent(player, advancement));
    }

    private static Events.State portal(int kind, MemorySegment e) {
        Class<? extends Event> type = switch (kind) {
            case SsEvents.event.ENTITY_PORTAL_ENTER -> EntityPortalEnterEvent.class;
            case SsEvents.event.ENTITY_PORTAL_READY -> EntityPortalReadyEvent.class;
            default -> EntityPortalExitEvent.class;
        };
        if (!Events.listens(type)) {
            return null;
        }
        Location from = Events.location(e, SsEvents.PortalEvent.from);
        Location to = Events.location(e, SsEvents.PortalEvent.to);
        VWorld w = to.getWorld() instanceof VWorld tw ? tw : WorldEvents.contextWorld();
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.PortalEvent.entity), null);
        if (entity == null) {
            return null;
        }
        PortalType portal = switch (e.get(JAVA_INT, SsEvents.PortalEvent.portal)) {
            case SsEvents.portal_kind.END -> PortalType.ENDER;
            case SsEvents.portal_kind.END_GATEWAY -> PortalType.END_GATEWAY;
            default -> PortalType.NETHER;
        };
        if (kind == SsEvents.event.ENTITY_PORTAL_ENTER) {
            return EventStates.Fire.of(e, new EntityPortalEnterEvent(entity, to, portal));
        }
        if (kind == SsEvents.event.ENTITY_PORTAL_READY) {
            World target = portalTarget(entity.getWorld());
            return EventStates.Fire.of(e, new EntityPortalReadyEvent(entity, target, portal));
        }
        Vector velocity = entity.getVelocity();
        var event = new EntityPortalExitEvent(entity, from.getWorld() == null ? to : from, to, velocity, velocity);
        Location written = to.clone();
        return EventStates.Fire.of(e, event, () -> {
            if (event.getTo() != null && !event.getTo().equals(written)) {
                Events.writeLocation(e, SsEvents.PortalEvent.to, event.getTo());
            }
        });
    }

    /** The world a nether portal leads to from {@code from}: the nether or the overworld. */
    private static World portalTarget(World from) {
        World.Environment env = from == null ? World.Environment.NORMAL : from.getEnvironment();
        World.Environment want = env == World.Environment.NETHER ? World.Environment.NORMAL : World.Environment.NETHER;
        for (World w : Layer.server.getWorlds()) {
            if (w.getEnvironment() == want) {
                return w;
            }
        }
        return from;
    }
}
