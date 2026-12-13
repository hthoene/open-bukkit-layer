// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.internals;

import org.bukkit.craftbukkit.block.CraftBlockState;

/** A block state of a block the plugin places, as Axiom makes it: a subclass of CraftBukkit's block state. */
public class PlacingState extends CraftBlockState {
    public PlacingState(
            org.bukkit.World world,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {
        super(world, pos, state);
    }
}
