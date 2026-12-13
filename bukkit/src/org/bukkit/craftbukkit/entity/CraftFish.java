// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftFish extends CraftWaterMob implements org.bukkit.entity.Fish {
    protected CraftFish(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.fish.AbstractFish getHandle() {
        org.openbukkit.NmsMode.require("CraftFish.getHandle");
        return (net.minecraft.world.entity.animal.fish.AbstractFish) org.openbukkit.NmsMode.handle(this);
    }
}
