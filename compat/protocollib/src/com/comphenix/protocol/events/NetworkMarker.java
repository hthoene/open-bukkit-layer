// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.events;

import com.comphenix.protocol.PacketType;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/** What happens after one packet: listeners to call and packets to send. */
public class NetworkMarker {
    private final ConnectionSide side;
    private final PacketType type;
    private Set<PacketPostListener> postListeners;
    private Deque<ScheduledPacket> scheduledPackets;

    public NetworkMarker(ConnectionSide side, PacketType type) {
        this.side = side;
        this.type = type;
    }

    public static boolean hasPostListeners(NetworkMarker marker) {
        return marker != null && !marker.getPostListeners().isEmpty();
    }

    /** The marker of an event; null when no listener asked for one. */
    public static NetworkMarker getNetworkMarker(PacketEvent event) {
        return event.networkMarker;
    }

    /** The scheduled packets of a marker; null without any. */
    public static Deque<ScheduledPacket> readScheduledPackets(NetworkMarker marker) {
        return marker.scheduledPackets;
    }

    public ConnectionSide getSide() {
        return side;
    }

    public PacketType getType() {
        return type;
    }

    public boolean addPostListener(PacketPostListener listener) {
        if (postListeners == null) {
            postListeners = new HashSet<>();
        }
        return postListeners.add(listener);
    }

    public boolean removePostListener(PacketPostListener listener) {
        return postListeners != null && postListeners.remove(listener);
    }

    public Set<PacketPostListener> getPostListeners() {
        return postListeners == null ? Set.of() : postListeners;
    }

    public Deque<ScheduledPacket> getScheduledPackets() {
        if (scheduledPackets == null) {
            scheduledPackets = new ArrayDeque<>();
        }
        return scheduledPackets;
    }
}
