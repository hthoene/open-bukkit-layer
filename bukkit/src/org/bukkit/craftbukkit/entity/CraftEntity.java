// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.NmsMode;
import org.bukkit.entity.Entity;

/**
 * Compatibility name of every entity: {@link #getHandle()} is the entity's mirror, an instance
 * of Mojang's class for its type (NMS mode). The build removes the bridge methods javac adds for
 * the covariant {@code getHandle()} of the subclasses: without them the JVM verifier would load
 * Mojang's classes as soon as a player object exists; this one implementation serves every
 * descriptor.
 */
public abstract class CraftEntity implements Entity {
    protected CraftEntity() {}

    public net.minecraft.world.entity.Entity getHandle() {
        NmsMode.require("CraftEntity.getHandle");
        return (net.minecraft.world.entity.Entity) NmsMode.handle(this);
    }

    public net.minecraft.world.entity.Entity getHandleRaw() {
        return getHandle();
    }
}
