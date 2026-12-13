// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/**
 * CraftBukkit's mobs with AI, in their place in the entity class hierarchy (see {@link
 * org.openbukkit.CraftEntities}). Plugins test for it (LagFixer); in NMS mode {@code getHandle()} is
 * the mob's mirror, without NMS mode no entity is an instance.
 */
public abstract class CraftCreature extends CraftMob implements org.bukkit.entity.Creature {
    protected CraftCreature(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.PathfinderMob getHandle() {
        org.openbukkit.NmsMode.require("CraftCreature.getHandle");
        return (net.minecraft.world.entity.PathfinderMob) org.openbukkit.NmsMode.handle(this);
    }
}
