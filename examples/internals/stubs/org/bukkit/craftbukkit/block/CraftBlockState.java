// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

/**
 * Compile-time stand-in (never in the plugin's jar): Paper's constructor of CraftBukkit's block
 * state that plugin subclasses call (Axiom), which the layer gives their superclass at run time.
 */
public abstract class CraftBlockState {
    protected CraftBlockState(
            org.bukkit.World world,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {}
}
