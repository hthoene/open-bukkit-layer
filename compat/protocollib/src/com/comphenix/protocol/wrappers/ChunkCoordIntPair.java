// SPDX-License-Identifier: GPL-3.0-only
package com.comphenix.protocol.wrappers;

/** The coordinates of a chunk. */
public class ChunkCoordIntPair {
    protected final int chunkX;
    protected final int chunkZ;

    public ChunkCoordIntPair(int x, int z) {
        this.chunkX = x;
        this.chunkZ = z;
    }

    /** The position of a block at a height in this chunk's origin column. */
    public BlockPosition getChunkPosition(int y) {
        return new BlockPosition((chunkX << 4) + 8, y, (chunkZ << 4) + 8);
    }

    public int getChunkX() {
        return chunkX;
    }

    public int getChunkZ() {
        return chunkZ;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof ChunkCoordIntPair o && o.chunkX == chunkX && o.chunkZ == chunkZ;
    }

    @Override
    public int hashCode() {
        return 31 * chunkX + chunkZ;
    }

    @Override
    public String toString() {
        return "ChunkCoordIntPair [x=" + chunkX + ", z=" + chunkZ + "]";
    }
}
