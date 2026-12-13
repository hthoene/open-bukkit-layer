// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftHanging extends CraftBlockAttachedEntity implements org.bukkit.entity.Hanging {
    protected CraftHanging(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.decoration.HangingEntity getHandle() {
        org.openbukkit.NmsMode.require("CraftHanging.getHandle");
        return (net.minecraft.world.entity.decoration.HangingEntity) org.openbukkit.NmsMode.handle(this);
    }
}
