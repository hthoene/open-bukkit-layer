// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class AbstractProjectile extends org.openbukkit.VEntity implements org.bukkit.entity.Projectile {
    protected AbstractProjectile(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.projectile.Projectile getHandle() {
        org.openbukkit.NmsMode.require("AbstractProjectile.getHandle");
        return (net.minecraft.world.entity.projectile.Projectile) org.openbukkit.NmsMode.handle(this);
    }
}
