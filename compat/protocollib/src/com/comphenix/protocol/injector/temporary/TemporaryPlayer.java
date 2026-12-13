// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.injector.temporary;

/**
 * ProtocolLib's stand-in player of a connection before its player exists. Plugins test packet
 * events' players against it ({@code instanceof}); the layer delivers no packets of such
 * connections, so no player is one ({@code PacketEvent.isPlayerTemporary()} is false).
 */
public abstract class TemporaryPlayer {
    private TemporaryPlayer() {}
}
