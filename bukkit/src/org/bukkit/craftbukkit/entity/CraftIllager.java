// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftIllager extends CraftRaider implements org.bukkit.entity.Illager {
    protected CraftIllager(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.monster.illager.AbstractIllager getHandle() {
        org.openbukkit.NmsMode.require("CraftIllager.getHandle");
        return (net.minecraft.world.entity.monster.illager.AbstractIllager) org.openbukkit.NmsMode.handle(this);
    }
}
