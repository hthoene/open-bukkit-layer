// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftComplexPart extends org.openbukkit.VEntity implements org.bukkit.entity.ComplexEntityPart {
    protected CraftComplexPart(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.boss.enderdragon.EnderDragonPart getHandle() {
        org.openbukkit.NmsMode.require("CraftComplexPart.getHandle");
        return (net.minecraft.world.entity.boss.enderdragon.EnderDragonPart) org.openbukkit.NmsMode.handle(this);
    }
}
