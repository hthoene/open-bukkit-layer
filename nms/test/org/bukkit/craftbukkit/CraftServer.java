// SPDX-License-Identifier: Apache-2.0
package org.bukkit.craftbukkit;

/**
 * Stand-in for the layer's server class in the offline self test: Paper's field
 * {@code MinecraftServer.server} has this type, so reflection over the shadow server needs it.
 */
public final class CraftServer {
    private CraftServer() {}
}
