// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.brigadier;

/**
 * Present as on Paper, where it is the Bukkit sender of a Mojang command source without one:
 * command libraries (CommandAPI) look it up by name to recognise that sender. The layer's sources
 * always have a sender (the console otherwise), so none is ever this one.
 */
public final class NullCommandSender {
    private NullCommandSender() {}
}
