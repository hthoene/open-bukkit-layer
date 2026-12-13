// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractNautilus extends CraftTameableAnimal implements org.bukkit.entity.AbstractNautilus {
    protected CraftAbstractNautilus(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.nautilus.AbstractNautilus getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractNautilus.getHandle");
        return (net.minecraft.world.entity.animal.nautilus.AbstractNautilus) org.openbukkit.NmsMode.handle(this);
    }
}
