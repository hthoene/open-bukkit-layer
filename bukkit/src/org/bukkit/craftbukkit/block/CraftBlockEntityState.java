// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

/**
 * Compatibility name of the snapshots of blocks with a block entity (chests, signs, spawners):
 * plugins tell such blocks by it ({@link CraftBlockStates#getBlockStateType}).
 */
public abstract class CraftBlockEntityState<T extends net.minecraft.world.level.block.entity.BlockEntity>
        extends CraftBlockState {
    protected CraftBlockEntityState() {}
}
