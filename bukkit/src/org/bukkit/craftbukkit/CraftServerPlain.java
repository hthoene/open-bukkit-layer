// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import dev.vanillite.bukkit.VServer;

/**
 * The superclass of the server object without NMS mode: as {@link CraftServerBase}, but without
 * members that name Mojang's types, so plugins that look up the server's methods by reflection
 * (Multiverse-Core) find none they cannot link.
 */
public abstract class CraftServerPlain extends VServer {
    protected CraftServerPlain() {}
}
