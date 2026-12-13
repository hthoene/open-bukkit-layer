// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftGolem extends CraftCreature implements org.bukkit.entity.Golem {
    protected CraftGolem(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.golem.AbstractGolem getHandle() {
        org.openbukkit.NmsMode.require("CraftGolem.getHandle");
        return (net.minecraft.world.entity.animal.golem.AbstractGolem) org.openbukkit.NmsMode.handle(this);
    }
}
