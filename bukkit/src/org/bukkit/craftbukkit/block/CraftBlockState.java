// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

import org.bukkit.block.BlockState;
import org.openbukkit.NmsMode;

/**
 * Compatibility name of block state snapshots: {@link #getHandle()} as Mojang's block state, its
 * position and the shadow level of its world (NMS mode).
 */
public abstract class CraftBlockState implements BlockState {
    protected CraftBlockState() {}

    /** The snapshot's block state id (the same ids on both sides: NMS mode checks them at start). */
    protected abstract int stateId();

    public net.minecraft.world.level.block.state.BlockState getHandle() {
        NmsMode.require("CraftBlockState.getHandle");
        return (net.minecraft.world.level.block.state.BlockState) NmsMode.blockState(stateId());
    }

    public net.minecraft.core.BlockPos getPosition() {
        return new net.minecraft.core.BlockPos(getX(), getY(), getZ());
    }

    /** The shadow level of the snapshot's world. */
    public net.minecraft.world.level.LevelAccessor getWorldHandle() {
        NmsMode.require("CraftBlockState.getWorldHandle");
        // Through Object: the verifier loads no Mojang class for it (see CraftBlock.getHandle).
        return (net.minecraft.world.level.LevelAccessor)
                (Object) ((org.bukkit.craftbukkit.CraftWorld) getWorld()).getHandle();
    }
}
