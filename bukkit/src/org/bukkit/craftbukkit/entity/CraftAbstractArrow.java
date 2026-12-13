// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractArrow extends AbstractProjectile implements org.bukkit.entity.AbstractArrow {
    protected CraftAbstractArrow(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    /** The arrow's own (its kind's mixin), not that of entities in general. */
    @Override
    public abstract org.bukkit.inventory.ItemStack getWeapon();

    @Override
    public net.minecraft.world.entity.projectile.arrow.AbstractArrow getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractArrow.getHandle");
        return (net.minecraft.world.entity.projectile.arrow.AbstractArrow) org.openbukkit.NmsMode.handle(this);
    }
}
