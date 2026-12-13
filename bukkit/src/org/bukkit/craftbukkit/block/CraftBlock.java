// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.CraftWorld;
import org.openbukkit.NmsMode;

/**
 * Compatibility name of blocks: plugins cast a {@link Block} to it and read its position and
 * Mojang's block state ({@link #getNMS()}) from the world's shadow level (NMS mode), whose block
 * reads and writes go to Soulshale. Without NMS mode the members that name Mojang's types are left
 * out of the class ({@code LayerLoader}).
 */
public abstract class CraftBlock implements Block {
    protected CraftBlock() {}

    public CraftWorld getCraftWorld() {
        return (CraftWorld) getWorld();
    }

    public net.minecraft.core.BlockPos getPosition() {
        return new net.minecraft.core.BlockPos(getX(), getY(), getZ());
    }

    /** The world's shadow level, which reads and writes this world's blocks. */
    public net.minecraft.world.level.LevelAccessor getHandle() {
        NmsMode.require("CraftBlock.getHandle");
        // Through Object: a ServerLevel returned as LevelAccessor makes the verifier load Mojang's
        // classes when this class links, also without NMS mode.
        return (net.minecraft.world.level.LevelAccessor)
                (Object) getCraftWorld().getHandle();
    }

    /** Paper's name of {@link #getHandle()}. */
    public net.minecraft.world.level.LevelAccessor getLevel() {
        return getHandle();
    }

    /** Mojang's state of the block. */
    public net.minecraft.world.level.block.state.BlockState getNMS() {
        NmsMode.require("CraftBlock.getNMS");
        return (net.minecraft.world.level.block.state.BlockState) NmsMode.blockState(stateId());
    }

    /** Paper's name of {@link #getNMS()}. */
    public net.minecraft.world.level.block.state.BlockState getBlockState() {
        return getNMS();
    }

    public net.minecraft.world.level.material.FluidState getNMSFluid() {
        return getNMS().getFluidState();
    }

    /** The block state id here (the same ids on both sides: NMS mode checks them at start). */
    protected abstract int stateId();

    /** The block of a level at a position: a shadow level's world's block. */
    public static CraftBlock at(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        NmsMode.require("CraftBlock.at");
        // Through Object: a ServerLevel where a Level is expected makes the verifier load Mojang's classes.
        Object l = level;
        if (level instanceof net.minecraft.world.level.ServerLevelAccessor s) {
            l = s.getLevel();
        }
        return (CraftBlock) world((net.minecraft.world.level.Level) l).getBlockAt(pos.getX(), pos.getY(), pos.getZ());
    }

    /** The Bukkit world of a shadow level, by its dimension. */
    static org.bukkit.World world(net.minecraft.world.level.Level level) {
        net.minecraft.resources.Identifier id = level.dimension().identifier();
        org.bukkit.World world =
                org.bukkit.Bukkit.getWorld(new org.bukkit.NamespacedKey(id.getNamespace(), id.getPath()));
        if (world == null) {
            throw new IllegalArgumentException("no world of dimension " + id);
        }
        return world;
    }

    public static net.minecraft.core.Direction blockFaceToNotch(BlockFace face) {
        if (face == null) {
            return null;
        }
        return switch (face) {
            case DOWN -> net.minecraft.core.Direction.DOWN;
            case UP -> net.minecraft.core.Direction.UP;
            case NORTH -> net.minecraft.core.Direction.NORTH;
            case SOUTH -> net.minecraft.core.Direction.SOUTH;
            case WEST -> net.minecraft.core.Direction.WEST;
            case EAST -> net.minecraft.core.Direction.EAST;
            default -> null;
        };
    }

    public static BlockFace notchToBlockFace(net.minecraft.core.Direction direction) {
        if (direction == null) {
            return BlockFace.SELF;
        }
        return switch (direction) {
            case DOWN -> BlockFace.DOWN;
            case UP -> BlockFace.UP;
            case NORTH -> BlockFace.NORTH;
            case SOUTH -> BlockFace.SOUTH;
            case WEST -> BlockFace.WEST;
            case EAST -> BlockFace.EAST;
        };
    }
}
