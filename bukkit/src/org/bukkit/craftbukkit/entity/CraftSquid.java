// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftSquid extends CraftAgeable implements org.bukkit.entity.Squid {
    protected CraftSquid(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.animal.squid.Squid getHandle() {
        org.openbukkit.NmsMode.require("CraftSquid.getHandle");
        return (net.minecraft.world.entity.animal.squid.Squid) org.openbukkit.NmsMode.handle(this);
    }
}
