// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.NmsMode;
import dev.soulshale.bukkit.VWorld;
import java.util.UUID;

/**
 * {@link CraftHumanEntity}'s members that name Mojang's types, declared here so that plugins
 * can reflect over CraftHumanEntity's own members without NMS mode (see {@link CraftEntityHandle}).
 */
public abstract class CraftHumanEntityHandle extends CraftLivingEntity implements org.bukkit.entity.HumanEntity {
    CraftHumanEntityHandle(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.player.Player getHandle() {
        NmsMode.require("CraftHumanEntity.getHandle");
        return (net.minecraft.world.entity.player.Player) NmsMode.handle(this);
    }
}
