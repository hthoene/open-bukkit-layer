// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

import dev.vanillite.bukkit.NmsMode;
import org.bukkit.block.BlockState;

/** Compatibility name of block state snapshots: {@link #getHandle()} as Mojang's block state (NMS mode). */
public abstract class CraftBlockState implements BlockState {
    protected CraftBlockState() {}

    /** The snapshot's block state id (the same ids on both sides: NMS mode checks them at start). */
    protected abstract int stateId();

    public net.minecraft.world.level.block.state.BlockState getHandle() {
        NmsMode.require("CraftBlockState.getHandle");
        return (net.minecraft.world.level.block.state.BlockState) NmsMode.blockState(stateId());
    }
}
