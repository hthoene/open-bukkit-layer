// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.lifecycle.event;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEventType;
import java.util.function.Predicate;

/**
 * Runs the plugins' lifecycle event handlers, under Paper's name. Plugin managers (PlugManX) fire
 * the {@code COMMANDS} handlers of a plugin they loaded at run time through it; the layer runs the
 * handlers ({@link org.openbukkit.PaperCommands}).
 */
public class LifecycleEventRunner {
    public static final LifecycleEventRunner INSTANCE = new LifecycleEventRunner();

    private LifecycleEventRunner() {}

    public <O extends LifecycleEventOwner, E extends LifecycleEvent> void callEvent(
            LifecycleEventType<O, ? super E, ?> eventType, E event) {
        callEvent(eventType, event, owner -> true);
    }

    /** Runs the handlers of {@code eventType} whose owner {@code ownerPredicate} accepts, with {@code event}. */
    public <O extends LifecycleEventOwner, E extends LifecycleEvent> void callEvent(
            LifecycleEventType<O, ? super E, ?> eventType, E event, Predicate<? super O> ownerPredicate) {
        org.openbukkit.PaperCommands.callEvent(eventType, event, ownerPredicate);
    }
}
