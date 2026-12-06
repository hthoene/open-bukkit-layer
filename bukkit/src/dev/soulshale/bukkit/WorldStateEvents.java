// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsEvents;
import dev.soulshale.jvm.abi.SsWorlds;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.event.Event;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.event.world.WorldUnloadEvent;

import static dev.soulshale.bukkit.Events.world;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Native world events → Bukkit events: chunks loading and unloading, worlds saving and
 * unloading, and weather changes (rain and thunder).
 */
final class WorldStateEvents {
    private WorldStateEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(ChunkLoadEvent.class, SsEvents.event.CHUNK_LOAD);
        m.put(ChunkUnloadEvent.class, SsEvents.event.CHUNK_UNLOAD);
        m.put(WorldSaveEvent.class, SsEvents.event.WORLD_SAVE);
        m.put(WeatherChangeEvent.class, SsEvents.event.WEATHER_CHANGE);
        m.put(ThunderChangeEvent.class, SsEvents.event.WEATHER_CHANGE);
        m.put(WorldUnloadEvent.class, SsEvents.event.WORLD_UNLOAD);
        m.put(org.bukkit.event.world.ChunkPopulateEvent.class, SsEvents.event.CHUNK_LOAD);
        m.put(org.bukkit.event.world.EntitiesUnloadEvent.class, SsEvents.event.CHUNK_UNLOAD);
        m.put(org.bukkit.event.world.EntitiesLoadEvent.class, SsEvents.event.CHUNK_LOAD);
        m.put(org.bukkit.event.world.TimeSkipEvent.class, SsEvents.event.TIME_SKIP);
        m.put(org.bukkit.event.world.ClockTimeSkipEvent.class, SsEvents.event.TIME_SKIP);
        m.put(PortalCreateEvent.class, SsEvents.event.PORTAL_CREATE);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.CHUNK_LOAD, SsEvents.event.CHUNK_UNLOAD -> chunk(kind, h.reinterpret(SsEvents.ChunkEvent.SIZE));
            case SsEvents.event.WORLD_SAVE, SsEvents.event.WORLD_UNLOAD -> worldEvent(kind, h.reinterpret(SsEvents.WorldEvent.SIZE));
            case SsEvents.event.WEATHER_CHANGE -> weather(h.reinterpret(SsEvents.WeatherChangeEvent.SIZE));
            case SsEvents.event.PORTAL_CREATE -> portal(h.reinterpret(SsEvents.PortalCreateEvent.SIZE));
            case SsEvents.event.TIME_SKIP -> timeSkip(h.reinterpret(SsEvents.TimeSkipEvent.SIZE));
            default -> null;
        };
    }

    private static Events.State chunk(int kind, MemorySegment e) {
        boolean load = kind == SsEvents.event.CHUNK_LOAD;
        VWorld w = world(e, SsEvents.ChunkEvent.world);
        boolean generated = e.get(JAVA_INT, SsEvents.ChunkEvent.generated) != 0;
        if (w == null || !(load ? EventStates.listens(ChunkLoadEvent.class, org.bukkit.event.world.ChunkPopulateEvent.class,
                org.bukkit.event.world.EntitiesLoadEvent.class)
                : EventStates.listens(ChunkUnloadEvent.class, org.bukkit.event.world.EntitiesUnloadEvent.class))) {
            return null;
        }
        var chunk = w.getChunkAt(e.get(JAVA_INT, SsEvents.ChunkEvent.x), e.get(JAVA_INT, SsEvents.ChunkEvent.z));
        List<Event> events = new ArrayList<>(2);
        if (load) {
            if (Events.listens(ChunkLoadEvent.class)) {
                events.add(new ChunkLoadEvent(chunk, generated));
            }
            // A new chunk is complete with its features when it loads: populated now.
            if (generated && Events.listens(org.bukkit.event.world.ChunkPopulateEvent.class)) {
                events.add(new org.bukkit.event.world.ChunkPopulateEvent(chunk));
            }
            // The chunk's entities load with it.
            if (Events.listens(org.bukkit.event.world.EntitiesLoadEvent.class)) {
                events.add(new org.bukkit.event.world.EntitiesLoadEvent(chunk, List.of(chunk.getEntities())));
            }
        } else {
            if (Events.listens(org.bukkit.event.world.EntitiesUnloadEvent.class)) {
                events.add(new org.bukkit.event.world.EntitiesUnloadEvent(chunk, List.of(chunk.getEntities())));
            }
            if (Events.listens(ChunkUnloadEvent.class)) {
                events.add(new ChunkUnloadEvent(chunk, true));
            }
        }
        if (events.isEmpty()) {
            return null;
        }
        if (!load) {
            return new EventStates.Fire(e, events, null);
        }
        w.loadEventChunk = VWorld.packChunk(chunk.getX(), chunk.getZ());
        return new EventStates.Fire(e, events, null).then(() -> w.loadEventChunk = VWorld.NO_CHUNK);
    }

    /** The world clock of a world for time skip events (the world's own). */
    static io.papermc.paper.world.WorldClock clock(VWorld w) {
        org.bukkit.NamespacedKey key = w.getKey();
        return new io.papermc.paper.world.WorldClock() {
            @Override
            public org.bukkit.NamespacedKey getKey() {
                return key;
            }
        };
    }

    private static Events.State timeSkip(MemorySegment e) {
        VWorld w = world(e, SsEvents.TimeSkipEvent.world);
        if (w == null || !EventStates.listens(org.bukkit.event.world.TimeSkipEvent.class,
                org.bukkit.event.world.ClockTimeSkipEvent.class)) {
            return null;
        }
        var reason = switch (e.get(JAVA_INT, SsEvents.TimeSkipEvent.reason)) {
            case SsEvents.time_skip_reason.COMMAND -> org.bukkit.event.world.ClockTimeSkipEvent.SkipReason.COMMAND;
            case SsEvents.time_skip_reason.CUSTOM -> org.bukkit.event.world.ClockTimeSkipEvent.SkipReason.CUSTOM;
            default -> org.bukkit.event.world.ClockTimeSkipEvent.SkipReason.NIGHT_SKIP;
        };
        long ticks = e.get(java.lang.foreign.ValueLayout.JAVA_LONG, SsEvents.TimeSkipEvent.ticks);
        // TimeSkipEvent is a ClockTimeSkipEvent: listeners of either get it.
        var event = new org.bukkit.event.world.TimeSkipEvent(w, clock(w), reason, ticks);
        return EventStates.Fire.of(e, event,
                () -> e.set(java.lang.foreign.ValueLayout.JAVA_LONG, SsEvents.TimeSkipEvent.ticks, event.getSkipAmount()));
    }

    /**
     * A nether portal is about to be lit (by fire, or for a traveller's way back): its blocks are
     * given as the portal block at its lowest corner, which tells plugins the portal's kind.
     */
    private static Events.State portal(MemorySegment e) {
        VWorld w = world(e, SsEvents.PortalCreateEvent.world);
        if (w == null || !Events.listens(PortalCreateEvent.class)) {
            return null;
        }
        java.util.UUID id = Events.uuid(e, SsEvents.PortalCreateEvent.entity);
        org.bukkit.entity.Entity entity = id.getMostSignificantBits() == 0 && id.getLeastSignificantBits() == 0 ? null
                : WorldEvents.entity(w, id, null);
        org.bukkit.block.BlockState corner = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.PortalCreateEvent.pos)).getState();
        corner.setType(org.bukkit.Material.NETHER_PORTAL);
        return EventStates.Fire.of(e, new PortalCreateEvent(new java.util.ArrayList<>(java.util.List.of(corner)), w, entity,
                entity == null ? PortalCreateEvent.CreateReason.FIRE : PortalCreateEvent.CreateReason.NETHER_PAIR));
    }

    private static Events.State worldEvent(int kind, MemorySegment e) {
        VWorld w = world(e, SsEvents.WorldEvent.world);
        boolean save = kind == SsEvents.event.WORLD_SAVE;
        if (w == null || !Events.listens(save ? WorldSaveEvent.class : WorldUnloadEvent.class)) {
            return null;
        }
        return EventStates.Fire.of(e, save ? new WorldSaveEvent(w) : new WorldUnloadEvent(w));
    }

    private static Events.State weather(MemorySegment e) {
        VWorld w = world(e, SsEvents.WeatherChangeEvent.world);
        if (w == null || !EventStates.listens(WeatherChangeEvent.class, ThunderChangeEvent.class)) {
            return null;
        }
        int to = e.get(JAVA_INT, SsEvents.WeatherChangeEvent.to);
        int from = e.get(JAVA_INT, SsEvents.WeatherChangeEvent.from);
        boolean rainNow = to != SsWorlds.weather.CLEAR;
        boolean thunderNow = to == SsWorlds.weather.THUNDER;
        boolean thunderBefore = from == SsWorlds.weather.THUNDER;
        boolean command = false;
        if (NativeProps.hasEventCauses()) {
            // the thunder flag itself: it is kept while it does not rain
            int thunder = e.get(JAVA_INT, SsEvents.WeatherChangeEvent.thunder);
            thunderBefore = (thunder & SsEvents.weather_thunder.BEFORE) != 0;
            thunderNow = (thunder & SsEvents.weather_thunder.NOW) != 0;
            command = e.get(JAVA_INT, SsEvents.WeatherChangeEvent.cause) == SsEvents.weather_cause.COMMAND;
        }
        List<Event> events = new ArrayList<>();
        if (rainNow != (from != SsWorlds.weather.CLEAR) && Events.listens(WeatherChangeEvent.class)) {
            events.add(new WeatherChangeEvent(w, rainNow,
                    command ? WeatherChangeEvent.Cause.COMMAND : WeatherChangeEvent.Cause.NATURAL));
        }
        if (thunderNow != thunderBefore && Events.listens(ThunderChangeEvent.class)) {
            events.add(new ThunderChangeEvent(w, thunderNow,
                    command ? ThunderChangeEvent.Cause.COMMAND : ThunderChangeEvent.Cause.NATURAL));
        }
        return events.isEmpty() ? null : new EventStates.Fire(e, events, null);
    }
}
