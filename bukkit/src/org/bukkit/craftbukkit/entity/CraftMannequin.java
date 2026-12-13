// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/**
 * Compatibility name of mannequins: plugins test entities against it ({@code instanceof}
 * CraftMannequin, Emotecraft). In NMS mode the server's mannequins are of this class.
 */
public abstract class CraftMannequin extends CraftLivingEntity implements org.bukkit.entity.Mannequin {
    protected CraftMannequin(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.decoration.Mannequin getHandle() {
        org.openbukkit.NmsMode.require("CraftMannequin.getHandle");
        return (net.minecraft.world.entity.decoration.Mannequin) org.openbukkit.NmsMode.handle(this);
    }
}
