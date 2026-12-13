// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftItemFrame extends CraftHanging implements org.bukkit.entity.ItemFrame {
    protected CraftItemFrame(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.decoration.ItemFrame getHandle() {
        org.openbukkit.NmsMode.require("CraftItemFrame.getHandle");
        return (net.minecraft.world.entity.decoration.ItemFrame) org.openbukkit.NmsMode.handle(this);
    }
}
