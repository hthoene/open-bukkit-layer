// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractVillager extends CraftAgeable implements org.bukkit.entity.AbstractVillager {
    protected CraftAbstractVillager(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.npc.villager.AbstractVillager getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractVillager.getHandle");
        return (net.minecraft.world.entity.npc.villager.AbstractVillager) org.openbukkit.NmsMode.handle(this);
    }
}
