// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

/** Compile-time stand-in (never in the plugin's jar): Paper's constructor that plugin subclasses call (SimplePets). */
public abstract class CraftLivingEntity extends CraftEntity {
    protected CraftLivingEntity(
            org.bukkit.craftbukkit.CraftServer server, net.minecraft.world.entity.LivingEntity entity) {
        super(server, entity);
    }
}
