// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/**
 * A player mirror's {@code connection} ({@code ServerGamePacketListenerImpl}), created without
 * its constructor: {@code send} is Mojang's own and ends in the mirror's {@link ShadowConnection};
 * a disconnect is Vanillite's kick. It never handles packets.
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
    public void tick() {}
}
