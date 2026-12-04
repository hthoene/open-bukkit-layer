// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.NmsMode;
import dev.soulshale.bukkit.VEntity;
import dev.soulshale.bukkit.VWorld;
import java.util.UUID;

/**
 * {@link CraftLivingEntity}'s members that name Mojang's types, declared here so that plugins
 * can reflect over CraftLivingEntity's own members without NMS mode (see {@link CraftEntityHandle}).
 */
public abstract class CraftLivingEntityHandle extends VEntity {
    CraftLivingEntityHandle(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.LivingEntity getHandle() {
        NmsMode.require("CraftLivingEntity.getHandle");
        return (net.minecraft.world.entity.LivingEntity) NmsMode.handle(this);
    }
}
