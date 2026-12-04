// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.NmsMode;
import org.bukkit.entity.Entity;

/**
 * {@link CraftEntity#getHandle()} (NMS mode), declared here and not in {@link CraftEntity}:
 * plugins reflect over CraftEntity's own members ({@code getDeclaredMethod}, LuckPerms), which
 * resolves every declared signature and would need Mojang's classes without NMS mode.
 */
public abstract class CraftEntityHandle implements Entity {
    CraftEntityHandle() {}

    public net.minecraft.world.entity.Entity getHandle() {
        NmsMode.require("CraftEntity.getHandle");
        return (net.minecraft.world.entity.Entity) NmsMode.handle(this);
    }

    public net.minecraft.world.entity.Entity getHandleRaw() {
        return getHandle();
    }
}
