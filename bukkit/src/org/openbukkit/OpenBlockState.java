// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/**
 * NMS mode: the base of plugin classes written against CraftBukkit's block state with Paper's
 * constructor {@code (World, BlockPos, BlockState)} (Axiom's state of a block it places, which it
 * hands to the place events): through the generated {@code OpenBlockState$Open} ({@link
 * Detached#rewrite}), a snapshot of that Mojang state at that position of the world.
 */
public abstract class OpenBlockState extends VBlockState {
    protected OpenBlockState(
            org.bukkit.World world,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {
        super((VWorld) world, pos.getX(), pos.getY(), pos.getZ(), net.minecraft.world.level.block.Block.getId(state));
    }
}
