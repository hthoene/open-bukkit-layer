// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAbstractWindCharge extends CraftFireball implements org.bukkit.entity.AbstractWindCharge {
    protected CraftAbstractWindCharge(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge getHandle() {
        org.openbukkit.NmsMode.require("CraftAbstractWindCharge.getHandle");
        return (net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge)
                org.openbukkit.NmsMode.handle(this);
    }
}
