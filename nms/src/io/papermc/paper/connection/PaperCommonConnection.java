// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.connection;

import net.minecraft.server.network.ServerCommonPacketListenerImpl;

/**
 * Paper's base of the connection objects of its connection API: the Mojang packet listener
 * behind a connection ({@code packetListener}), which plugins read (Emotecraft, by a
 * {@code VarHandle} on this field).
 */
public abstract class PaperCommonConnection<T extends ServerCommonPacketListenerImpl>
        implements PlayerCommonConnection {
    protected final T packetListener;

    protected PaperCommonConnection(T packetListener) {
        this.packetListener = packetListener;
    }
}
