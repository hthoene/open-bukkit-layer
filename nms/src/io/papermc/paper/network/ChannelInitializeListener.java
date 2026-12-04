// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.network;

import io.netty.channel.Channel;

/**
 * Paper's hook for plugins that add their handlers to every new connection's channel
 * (ViaVersion): called once the channel's pipeline is set up.
 */
@FunctionalInterface
public interface ChannelInitializeListener {
    void afterInitChannel(Channel channel);
}
