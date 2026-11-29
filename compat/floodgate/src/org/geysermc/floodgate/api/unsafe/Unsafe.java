// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api.unsafe;

import java.util.UUID;
import org.geysermc.floodgate.api.player.FloodgatePlayer;

/** Raw Bedrock packets; not offered by Vanillite (the frontend translates every packet). */
public interface Unsafe {
    void sendPacket(UUID bedrockPlayer, int packetId, byte[] packetData);

    default void sendPacket(FloodgatePlayer player, int packetId, byte[] packetData) {
        sendPacket(player.getCorrectUniqueId(), packetId, packetData);
    }
}
