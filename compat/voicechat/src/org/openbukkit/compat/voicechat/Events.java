// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.voicechat;

import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.VoicechatSocket;
import de.maxhenkel.voicechat.api.events.Event;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartingEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.Bukkit;

/**
 * The events of the API's plugins: the voice chat starting, started and stopped. Handlers run
 * by priority, highest first; events of the voice chat's players and sounds do not fire here.
 */
final class Events {
    private record Handler(String plugin, Class<?> type, Consumer<Event> consumer, int priority) {}

    private final List<Handler> handlers = new ArrayList<>();

    /** The registration of one API plugin. */
    EventRegistration registration(String plugin) {
        return new EventRegistration() {
            @Override
            @SuppressWarnings("unchecked")
            public <T extends Event> void registerEvent(Class<T> type, Consumer<T> consumer, int priority) {
                synchronized (Events.this) {
                    handlers.add(new Handler(plugin, type, (Consumer<Event>) consumer, priority));
                }
            }
        };
    }

    /** Fires {@code event} to the handlers of {@code plugin} (null: all); true when it was cancelled. */
    boolean fire(Event event, String plugin) {
        List<Handler> matching;
        synchronized (this) {
            matching = handlers.stream()
                    .filter(h -> (plugin == null || h.plugin.equals(plugin)) && h.type.isInstance(event))
                    .sorted(Comparator.comparingInt(Handler::priority).reversed())
                    .toList();
        }
        for (Handler h : matching) {
            try {
                h.consumer.accept(event);
            } catch (Throwable t) {
                Bukkit.getLogger()
                        .log(Level.WARNING, "[voicechat] Event " + event + " of plugin " + h.plugin + " failed", t);
            }
        }
        return event.isCancelled();
    }

    /** An event that cannot be cancelled. */
    private abstract static class Plain implements Event {
        private final VoicechatServerApi api;

        Plain(VoicechatServerApi api) {
            this.api = api;
        }

        public VoicechatServerApi getVoicechat() {
            return api;
        }

        @Override
        public boolean isCancellable() {
            return false;
        }

        @Override
        public boolean cancel() {
            return false;
        }

        @Override
        public boolean isCancelled() {
            return false;
        }
    }

    static final class Starting extends Plain implements VoicechatServerStartingEvent {
        Starting(VoicechatServerApi api) {
            super(api);
        }

        @Override
        public void setSocketImplementation(VoicechatSocket socket) {
            Unsupported.once("VoicechatServerStartingEvent.setSocketImplementation");
        }

        @Override
        public VoicechatSocket getSocketImplementation() {
            return null;
        }
    }

    static final class Started extends Plain implements VoicechatServerStartedEvent {
        Started(VoicechatServerApi api) {
            super(api);
        }
    }

    static final class Stopped extends Plain implements VoicechatServerStoppedEvent {
        Stopped(VoicechatServerApi api) {
            super(api);
        }
    }
}
