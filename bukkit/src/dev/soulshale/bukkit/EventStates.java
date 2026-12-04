// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsEvents;
import java.lang.foreign.MemorySegment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;

/**
 * The native events of the areas in {@link PlayerEvents}, {@link EntityEvents},
 * {@link BlockEvents}, {@link ContainerEvents} and {@link WorldStateEvents}: their Bukkit event
 * classes and the state that runs one native event's Bukkit events through the priorities.
 */
final class EventStates {
    private EventStates() {}

    /** The Bukkit event classes (internal names) of these areas → native kinds. */
    static void kinds(Map<String, Integer> m) {
        Map<Class<? extends Event>, Integer> k = new HashMap<>();
        PlayerEvents.kinds(k);
        EntityEvents.kinds(k);
        BlockEvents.kinds(k);
        ContainerEvents.kinds(k);
        WorldStateEvents.kinds(k);
        LivingEvents.kinds(k);
        PlayerActionEvents.kinds(k);
        GameplayEvents.kinds(k);
        ActionEvents.kinds(k);
        k.forEach((c, kind) -> m.put(c.getName().replace('.', '/'), kind));
    }

    /** The state of a native event of these areas; null when no listener wants it. */
    static Events.State create(int kind, MemorySegment header) {
        if (kind >= SsEvents.event.CHUNK_LOAD && kind <= SsEvents.event.WORLD_UNLOAD) {
            return WorldStateEvents.create(kind, header);
        }
        Events.State s = GameplayEvents.create(kind, header);
        if (s == null) {
            s = ActionEvents.create(kind, header);
        }
        if (s == null) {
            s = PlayerEvents.create(kind, header);
        }
        if (s == null) {
            s = EntityEvents.create(kind, header);
        }
        if (s == null) {
            s = BlockEvents.create(kind, header);
        }
        if (s == null) {
            s = LivingEvents.create(kind, header);
        }
        if (s == null) {
            s = PlayerActionEvents.create(kind, header);
        }
        return s == null ? ContainerEvents.create(kind, header) : s;
    }

    /** Whether any of the classes has a listener. */
    @SafeVarargs
    static boolean listens(Class<? extends Event>... types) {
        for (Class<? extends Event> t : types) {
            if (Events.listens(t)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Bukkit events of one native event, called in order at each priority; any cancelled one
     * cancels the native event. {@code after} writes the other changes back after each stage
     * before {@code MONITOR}.
     */
    static final class Fire extends Events.State {
        private final List<Event> events;
        private final Runnable after;

        Fire(MemorySegment header, List<Event> events, Runnable after) {
            super(header);
            this.events = events;
            this.after = after;
            for (Event e : events) {
                if (e instanceof Cancellable c) {
                    c.setCancelled(cancelled());
                }
            }
        }

        static Fire of(MemorySegment header, Event event) {
            return event == null ? null : new Fire(header, List.of(event), null);
        }

        static Fire of(MemorySegment header, Event event, Runnable after) {
            return event == null ? null : new Fire(header, List.of(event), after);
        }

        @Override
        void stage(EventPriority p) {
            boolean cancelled = false;
            for (Event e : events) {
                if (e instanceof Cancellable c) {
                    c.setCancelled(c.isCancelled() || cancelled);
                }
                Layer.server.pluginManager.call(e, p);
                cancelled |= e instanceof Cancellable c && c.isCancelled();
            }
            if (p != EventPriority.MONITOR) {
                if (events.stream().anyMatch(e -> e instanceof Cancellable)) {
                    cancel(cancelled);
                }
                if (after != null) {
                    after.run();
                }
            }
        }
    }
}
