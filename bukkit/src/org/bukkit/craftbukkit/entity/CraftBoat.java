// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftBoat extends CraftVehicle implements org.bukkit.entity.Boat {
    protected CraftBoat(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.vehicle.boat.AbstractBoat getHandle() {
        org.openbukkit.NmsMode.require("CraftBoat.getHandle");
        return (net.minecraft.world.entity.vehicle.boat.AbstractBoat) org.openbukkit.NmsMode.handle(this);
    }
}
