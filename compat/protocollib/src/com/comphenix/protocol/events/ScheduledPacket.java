// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.events;

import com.comphenix.protocol.PacketStream;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.google.common.base.Preconditions;
import org.bukkit.entity.Player;

/** A packet to send after another one ({@link PacketEvent#schedule}). */
public class ScheduledPacket {
    private PacketContainer packet;
    private Player target;
    private boolean filtered;

    public ScheduledPacket(PacketContainer packet, Player target, boolean filtered) {
        this.packet = Preconditions.checkNotNull(packet, "packet cannot be NULL");
        this.target = Preconditions.checkNotNull(target, "target cannot be NULL");
        this.filtered = filtered;
    }

    /** A packet no listener sees. */
    public static ScheduledPacket fromSilent(PacketContainer packet, Player target) {
        return new ScheduledPacket(packet, target, false);
    }

    /** A packet that goes through the listeners. */
    public static ScheduledPacket fromFiltered(PacketContainer packet, Player target) {
        return new ScheduledPacket(packet, target, true);
    }

    public PacketContainer getPacket() {
        return packet;
    }

    public void setPacket(PacketContainer packet) {
        this.packet = Preconditions.checkNotNull(packet, "packet cannot be NULL");
    }

    public Player getTarget() {
        return target;
    }

    public void setTarget(Player target) {
        this.target = Preconditions.checkNotNull(target, "target cannot be NULL");
    }

    public boolean isFiltered() {
        return filtered;
    }

    public void setFiltered(boolean filtered) {
        this.filtered = filtered;
    }

    public PacketType.Sender getSender() {
        return packet.getType().getSender();
    }

    public void schedule() {
        schedule(ProtocolLibrary.getProtocolManager());
    }

    public void schedule(PacketStream stream) {
        Preconditions.checkNotNull(stream, "stream cannot be NULL");
        if (getSender() == PacketType.Sender.CLIENT) {
            stream.receiveClientPacket(target, packet, filtered);
        } else {
            stream.sendServerPacket(target, packet, filtered);
        }
    }

    @Override
    public String toString() {
        return "ScheduledPacket[packet=" + packet + ", target=" + target + ", filtered=" + filtered + "]";
    }
}
