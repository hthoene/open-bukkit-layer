// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftFireball extends AbstractProjectile implements org.bukkit.entity.Fireball {
    protected CraftFireball(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile getHandle() {
        org.openbukkit.NmsMode.require("CraftFireball.getHandle");
        return (net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile)
                org.openbukkit.NmsMode.handle(this);
    }
}
