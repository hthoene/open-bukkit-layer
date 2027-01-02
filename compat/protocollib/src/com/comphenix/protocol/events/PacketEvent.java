// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.events;

import com.comphenix.protocol.PacketType;
import java.util.EventObject;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;

/**
 * A packet on its way to or from a player. On Soulshale listeners run where the server writes and
 * reads packets (network threads), like ProtocolLib's listeners on Paper's Netty threads.
 */
public class PacketEvent extends EventObject implements Cancellable {
    private static final long serialVersionUID = 1L;

    private transient PacketContainer packet;
    private final transient Player player;
    private final boolean serverPacket;
    private boolean cancel;
    private boolean readOnly;
    private boolean replaced;
    /** What happens after the packet; null until asked for. */
    transient NetworkMarker networkMarker;

    public PacketEvent(Object source) {
        super(source);
        this.player = null;
        this.serverPacket = false;
    }

    private PacketEvent(Object source, PacketContainer packet, Player player, boolean serverPacket) {
        super(source);
        this.packet = packet;
        this.player = player;
        this.serverPacket = serverPacket;
    }

    public static PacketEvent fromClient(Object source, PacketContainer packet, Player client) {
        return new PacketEvent(source, packet, client, false);
    }

    public static PacketEvent fromServer(Object source, PacketContainer packet, Player recipient) {
        return new PacketEvent(source, packet, recipient, true);
    }

    public boolean isAsync() {
        return true;
    }

    public PacketContainer getPacket() {
        return packet;
    }

    public void setPacket(PacketContainer packet) {
        if (readOnly) {
            throw new IllegalStateException("The packet event is read-only.");
        }
        if (packet == null) {
            throw new IllegalArgumentException("Cannot set packet to null. Use setCancelled() instead.");
        }
        this.packet = packet;
        this.replaced = true;
    }

    /** Whether {@link #setPacket} replaced the packet. */
    public boolean isReplaced() {
        return replaced;
    }

    @Deprecated
    public int getPacketID() {
        return packet.getId();
    }

    public PacketType getPacketType() {
        return packet.getType();
    }

    @Override
    public boolean isCancelled() {
        return cancel;
    }

    @Override
    public void setCancelled(boolean cancel) {
        if (readOnly) {
            throw new IllegalStateException("The packet event is read-only.");
        }
        this.cancel = cancel;
    }

    /** Sets the cancel state without the read-only check (the layer's own use). */
    public void initCancelled(boolean cancel) {
        this.cancel = cancel;
    }

    /** Where to add what happens after this packet of the server. */
    public NetworkMarker getNetworkMarker() {
        if (networkMarker == null) {
            if (!serverPacket) {
                throw new IllegalStateException(
                        "Add the option ListenerOptions.INTERCEPT_INPUT_BUFFER to your listener.");
            }
            networkMarker = new NetworkMarker(ConnectionSide.SERVER_SIDE, getPacketType());
        }
        return networkMarker;
    }

    public void setNetworkMarker(NetworkMarker networkMarker) {
        this.networkMarker = com.google.common.base.Preconditions.checkNotNull(networkMarker, "marker cannot be NULL");
    }

    /** Sends {@code scheduled} after this packet. */
    public void schedule(ScheduledPacket scheduled) {
        getNetworkMarker().getScheduledPackets().add(scheduled);
    }

    public boolean unschedule(ScheduledPacket scheduled) {
        return networkMarker != null && networkMarker.getScheduledPackets().remove(scheduled);
    }

    public Player getPlayer() {
        return player;
    }

    public boolean isPlayerTemporary() {
        return false;
    }

    public boolean isFiltered() {
        return true;
    }

    public boolean isServerPacket() {
        return serverPacket;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
    }

    public boolean isAsynchronous() {
        return true;
    }

    public PacketEvent getBundle() {
        return null;
    }

    @Override
    public String toString() {
        return "PacketEvent[player=" + player + ", packet=" + packet + "]";
    }
}
