// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/**
 * A player mirror's connection: Mojang's {@code Connection} on a {@link VirtualChannel}.
 * Outbound packets take Mojang's own path to the channel; inbound packets that plugin handlers
 * pass on stop here (Soulshale already handles the player's packets), and a disconnect is
 * Soulshale's kick.
 */
final class ShadowConnection extends Connection {
    private final java.util.UUID player;

    ShadowConnection(java.util.UUID player) {
        super(PacketFlow.SERVERBOUND);
        this.player = player;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Packet<?> packet) {
        // Soulshale has handled the packet; the shadow listener must not.
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
        Nms.host().kick(player, Values.toJson(details.reason()));
    }
}
