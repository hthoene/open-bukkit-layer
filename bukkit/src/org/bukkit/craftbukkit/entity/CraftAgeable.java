// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAgeable extends CraftCreature implements org.bukkit.entity.Ageable {
    protected CraftAgeable(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.AgeableMob getHandle() {
        org.openbukkit.NmsMode.require("CraftAgeable.getHandle");
        return (net.minecraft.world.entity.AgeableMob) org.openbukkit.NmsMode.handle(this);
    }
}
