// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

/** Compile-time stand-in (never in the plugin's jar): Paper's constructor that plugin subclasses call (MyPet). */
public abstract class CraftMob extends CraftLivingEntity {
    protected CraftMob(org.bukkit.craftbukkit.CraftServer server, net.minecraft.world.entity.Mob entity) {
        super(server, entity);
    }
}
