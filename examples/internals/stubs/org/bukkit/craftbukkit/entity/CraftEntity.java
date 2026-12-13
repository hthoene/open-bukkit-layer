// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

/**
 * Compile-time stand-in (never in the plugin's jar): Paper's constructor of CraftBukkit's entity
 * that plugin subclasses call (BigDoors, BetterHud), which the layer gives their superclass at run time.
 */
public abstract class CraftEntity {
    protected CraftEntity(org.bukkit.craftbukkit.CraftServer server, net.minecraft.world.entity.Entity entity) {}
}
