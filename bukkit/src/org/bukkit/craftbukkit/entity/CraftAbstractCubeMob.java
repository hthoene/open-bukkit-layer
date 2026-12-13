// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractCubeMob extends CraftMob implements org.bukkit.entity.AbstractCubeMob {
    protected CraftAbstractCubeMob(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.monster.cubemob.AbstractCubeMob getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractCubeMob.getHandle");
        return (net.minecraft.world.entity.monster.cubemob.AbstractCubeMob) org.openbukkit.NmsMode.handle(this);
    }
}
