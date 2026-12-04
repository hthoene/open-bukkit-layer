// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api.event;

import java.util.function.Consumer;
import org.geysermc.event.subscribe.Subscriber;

/**
 * Floodgate's event bus. Soulshale fires no Floodgate events (Bukkit events cover joins and quits), so
 * subscribing succeeds and the subscriber is never called.
 */
public interface FloodgateEventBus {
    <T> Subscriber<T> subscribe(Class<T> eventClass, Consumer<? super T> consumer);

    default void unsubscribe(Subscriber<?> subscriber) {}

    default boolean fire(Object event) {
        return true;
    }

    /** The bus {@link org.geysermc.floodgate.api.InstanceHolder#getEventBus()} returns. */
    FloodgateEventBus NONE = new FloodgateEventBus() {
        @Override
        public <T> Subscriber<T> subscribe(Class<T> eventClass, Consumer<? super T> consumer) {
            return new Subscriber<>() {
                @Override
                public Class<T> eventClass() {
                    return eventClass;
                }

                @Override
                public void invoke(T event) {
                    consumer.accept(event);
                }
            };
        }
    };
}
