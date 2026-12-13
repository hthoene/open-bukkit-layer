// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

/** Compile-time stand-in (never in the plugin's jar): Paper's server class, which the layer generates at run time. */
public abstract class CraftServer {
    public abstract net.minecraft.server.dedicated.DedicatedServer getServer();
}
