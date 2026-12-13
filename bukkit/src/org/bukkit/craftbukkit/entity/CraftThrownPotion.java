// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftThrownPotion extends CraftThrowableProjectile implements org.bukkit.entity.ThrownPotion {
    protected CraftThrownPotion(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion getHandle() {
        org.openbukkit.NmsMode.require("CraftThrownPotion.getHandle");
        return (net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion)
                org.openbukkit.NmsMode.handle(this);
    }
}
