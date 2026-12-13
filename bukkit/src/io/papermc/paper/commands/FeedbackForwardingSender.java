// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.commands;

/**
 * Present as on Paper, where it is the sender of {@code Server.createCommandSender}: plugins
 * (DiscordSRV) look this class up by name to tell whether that method exists. The layer's sender
 * of that method forwards the feedback the same way.
 */
public final class FeedbackForwardingSender {
    private FeedbackForwardingSender() {}
}
