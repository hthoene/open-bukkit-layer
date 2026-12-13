// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftWaterMob extends CraftCreature implements org.bukkit.entity.WaterMob {
    protected CraftWaterMob(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.fish.WaterAnimal getHandle() {
        org.openbukkit.NmsMode.require("CraftWaterMob.getHandle");
        return (net.minecraft.world.entity.animal.fish.WaterAnimal) org.openbukkit.NmsMode.handle(this);
    }
}
