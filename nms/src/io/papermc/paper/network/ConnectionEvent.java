// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.network;

/**
 * Paper's user events of a connection's channel: Paper fires them when it adds or removes the
 * compression handlers, and network plugins (PacketEvents, ViaVersion) look them up by name to
 * move their handlers around those. A tapped channel ({@code org.openbukkit.nms.TapChannel})
 * carries bodies after Soulshale's compression, so it never fires them.
 */
public enum ConnectionEvent {
    COMPRESSION_THRESHOLD_SET,
    COMPRESSION_DISABLED
}
