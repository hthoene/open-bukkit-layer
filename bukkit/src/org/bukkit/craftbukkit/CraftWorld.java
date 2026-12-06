// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import dev.soulshale.bukkit.NmsMode;
import org.bukkit.World;

/** Compatibility name of worlds: {@link #getHandle()} is the world's shadow {@code ServerLevel} (NMS mode). */
public abstract class CraftWorld implements World {
    protected CraftWorld() {}

    /** Declared again by the world's class (Orebfuscator looks it up there only, not in superclasses). */
    @dev.soulshale.bukkit.Impl.Mirrored
    public net.minecraft.server.level.ServerLevel getHandle() {
        NmsMode.require("CraftWorld.getHandle");
        return (net.minecraft.server.level.ServerLevel) NmsMode.level(this);
    }
}
