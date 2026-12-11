// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.chunk_system.level.entity;

import net.minecraft.world.level.Level;

/** Paper's entities of one loaded chunk ({@link EntityLookup#getChunk}), read from the world when asked. */
public final class ChunkEntitySlices {
    private final Level level;
    public final int chunkX;
    public final int chunkZ;

    ChunkEntitySlices(Level level, int chunkX, int chunkZ) {
        this.level = level;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    /** Whether no entity is in the chunk. */
    public boolean isEmpty() {
        return org.openbukkit.nms.PaperMembers.chunkEntities(level, chunkX, chunkZ).length == 0;
    }
}
