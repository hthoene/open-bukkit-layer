// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.network;

import io.netty.channel.Channel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;

/**
 * Paper's registry of {@link ChannelInitializeListener}s by key. Soulshale calls them for the
 * channel of every connection while the network is tapped ({@code org.openbukkit.nms.Taps}); a
 * registered listener starts the tap. Listeners run in the order they were added.
 */
public final class ChannelInitializeListenerHolder {
    private ChannelInitializeListenerHolder() {}

    private static final Map<Key, ChannelInitializeListener> LISTENERS = new LinkedHashMap<>();

    public static synchronized boolean hasListener(Key key) {
        return LISTENERS.containsKey(key);
    }

    public static synchronized Map<Key, ChannelInitializeListener> getListeners() {
        return Map.copyOf(LISTENERS);
    }

    public static void addListener(Key key, ChannelInitializeListener listener) {
        boolean first;
        synchronized (ChannelInitializeListenerHolder.class) {
            first = LISTENERS.isEmpty();
            LISTENERS.put(key, listener);
        }
        if (first) {
            // The tap starts now, not with its next check: a player joining right after the
            // plugin enabled has its connection tapped from the start, as on Paper.
            org.openbukkit.nms.Taps.wake();
        }
    }

    public static synchronized ChannelInitializeListener removeListener(Key key) {
        return LISTENERS.remove(key);
    }

    /** Whether any listener is registered. */
    public static synchronized boolean any() {
        return !LISTENERS.isEmpty();
    }

    public static void callListeners(Channel channel) {
        List<ChannelInitializeListener> listeners;
        synchronized (ChannelInitializeListenerHolder.class) {
            listeners = List.copyOf(LISTENERS.values());
        }
        for (ChannelInitializeListener listener : listeners) {
            listener.afterInitChannel(channel);
        }
    }
}
