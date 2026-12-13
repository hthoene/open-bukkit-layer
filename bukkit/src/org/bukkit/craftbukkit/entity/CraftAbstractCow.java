// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractCow extends CraftAnimals implements org.bukkit.entity.AbstractCow {
    protected CraftAbstractCow(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.cow.AbstractCow getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractCow.getHandle");
        return (net.minecraft.world.entity.animal.cow.AbstractCow) org.openbukkit.NmsMode.handle(this);
    }
}
