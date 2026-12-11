// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

/**
 * A moving piston ({@code minecraft:moving_piston}, block entity {@code minecraft:piston}): the
 * block it moves, its direction and whether it extends, from the block entity's data.
 */
public abstract class VMovingPiston extends VTileState implements io.papermc.paper.block.MovingPiston {
    /** {@code Direction.from3DDataValue}: down, up, north, south, west, east. */
    private static final BlockFace[] FACES = {
        BlockFace.DOWN, BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST
    };

    protected VMovingPiston(VWorld world, int x, int y, int z, int state) {
        super(world, x, y, z, state);
    }

    /** {@code blockState}: the block being moved; air without one. */
    @Override
    public BlockData getMovingBlock() {
        BlockData data = VEntityKinds.blockData(get("blockState"));
        return data != null ? data : org.bukkit.Bukkit.createBlockData(org.bukkit.Material.AIR);
    }

    /** {@code facing}: the direction the block moves in. */
    @Override
    public BlockFace getDirection() {
        return FACES[Math.floorMod(getInt("facing", 0), FACES.length)];
    }

    @Override
    public boolean isExtending() {
        return getBool("extending");
    }

    /** {@code source}: the moving block is the piston's own head. */
    @Override
    public boolean isPistonHead() {
        return getBool("source");
    }
}
