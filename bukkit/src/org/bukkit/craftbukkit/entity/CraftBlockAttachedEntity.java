// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftBlockAttachedEntity extends org.openbukkit.VEntity {
    protected CraftBlockAttachedEntity(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.decoration.BlockAttachedEntity getHandle() {
        org.openbukkit.NmsMode.require("CraftBlockAttachedEntity.getHandle");
        return (net.minecraft.world.entity.decoration.BlockAttachedEntity) org.openbukkit.NmsMode.handle(this);
    }
}
