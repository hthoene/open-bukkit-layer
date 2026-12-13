// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftSizedFireball extends CraftFireball implements org.bukkit.entity.SizedFireball {
    protected CraftSizedFireball(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.projectile.hurtingprojectile.Fireball getHandle() {
        org.openbukkit.NmsMode.require("CraftSizedFireball.getHandle");
        return (net.minecraft.world.entity.projectile.hurtingprojectile.Fireball) org.openbukkit.NmsMode.handle(this);
    }
}
