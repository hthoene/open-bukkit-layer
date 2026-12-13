// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAnimals extends CraftAgeable implements org.bukkit.entity.Animals {
    protected CraftAnimals(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.Animal getHandle() {
        org.openbukkit.NmsMode.require("CraftAnimals.getHandle");
        return (net.minecraft.world.entity.animal.Animal) org.openbukkit.NmsMode.handle(this);
    }
}
