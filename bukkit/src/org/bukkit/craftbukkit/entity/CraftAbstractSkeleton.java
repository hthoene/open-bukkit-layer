// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractSkeleton extends CraftMonster implements org.bukkit.entity.AbstractSkeleton {
    protected CraftAbstractSkeleton(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.monster.skeleton.AbstractSkeleton getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractSkeleton.getHandle");
        return (net.minecraft.world.entity.monster.skeleton.AbstractSkeleton) org.openbukkit.NmsMode.handle(this);
    }
}
