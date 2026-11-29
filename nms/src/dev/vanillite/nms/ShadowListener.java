// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/**
 * A player mirror's {@code connection} ({@code ServerGamePacketListenerImpl}), created without
 * its constructor: {@code send} is Mojang's own and ends in the mirror's {@link ShadowConnection};
 * a disconnect is Vanillite's kick. It handles only the packets of menus that plugins run
 * ({@link ShadowMenus}), and tells those menus which screens it opens.
 */
final class ShadowListener extends ServerGamePacketListenerImpl {
    private ShadowListener() {
        super(null, null, null, null);
        throw new AssertionError("allocated, never constructed");
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
        Nms.host().kick(player.getUUID(), Values.toJson(details.reason()));
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener) {
        ShadowMenus.sent(player, packet);
        super.send(packet, listener);
    }

    @Override
    public void tick() {}
}
