// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.connection;

import org.bukkit.event.player.PlayerKickEvent;

/** Paper's reason of a disconnect that Mojang's packet listeners take next to the message. */
public record DisconnectionReason(PlayerKickEvent.Cause cause) {
    public static final DisconnectionReason UNKNOWN = new DisconnectionReason(PlayerKickEvent.Cause.UNKNOWN);
    public static final DisconnectionReason INVALID_PAYLOAD =
            new DisconnectionReason(PlayerKickEvent.Cause.INVALID_PAYLOAD);
}
