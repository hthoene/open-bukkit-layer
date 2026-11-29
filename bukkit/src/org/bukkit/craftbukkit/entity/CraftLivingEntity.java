// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.NmsMode;
import dev.soulshale.bukkit.VEntity;
import dev.soulshale.bukkit.VWorld;
import java.util.UUID;

/** Compatibility name of living entities (players): {@link #getHandle()} as a {@code LivingEntity}. */
public abstract class CraftLivingEntity extends VEntity {
    protected CraftLivingEntity(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.LivingEntity getHandle() {
        NmsMode.require("CraftLivingEntity.getHandle");
        return (net.minecraft.world.entity.LivingEntity) NmsMode.handle(this);
    }
}
