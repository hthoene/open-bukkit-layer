// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractHorse extends CraftAnimals implements org.bukkit.entity.AbstractHorse {
    protected CraftAbstractHorse(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.equine.AbstractHorse getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractHorse.getHandle");
        return (net.minecraft.world.entity.animal.equine.AbstractHorse) org.openbukkit.NmsMode.handle(this);
    }
}
