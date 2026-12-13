// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftAmbient extends CraftMob implements org.bukkit.entity.Ambient {
    protected CraftAmbient(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.ambient.AmbientCreature getHandle() {
        org.openbukkit.NmsMode.require("CraftAmbient.getHandle");
        return (net.minecraft.world.entity.ambient.AmbientCreature) org.openbukkit.NmsMode.handle(this);
    }
}
