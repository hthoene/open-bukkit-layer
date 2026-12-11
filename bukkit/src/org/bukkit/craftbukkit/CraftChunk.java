// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import org.bukkit.Chunk;
import org.openbukkit.NmsMode;

/**
 * Compatibility name of chunks: {@link #getHandle} is the loaded chunk of the world's shadow level
 * (NMS mode), with the chunk's block entities; Soulshale keeps its blocks.
 */
public abstract class CraftChunk implements Chunk {
    protected CraftChunk() {}

    public CraftWorld getCraftWorld() {
        return (CraftWorld) getWorld();
    }

    /**
     * The chunk as Mojang's, loaded first if it is not (as Paper's {@code getChunk(x, z, status)});
     * null only when it cannot load here. The status is not looked at: loaded chunks are full.
     */
    public net.minecraft.world.level.chunk.ChunkAccess getHandle(
            net.minecraft.world.level.chunk.status.ChunkStatus status) {
        NmsMode.require("CraftChunk.getHandle");
        Object chunk = NmsMode.chunk(getWorld(), getX(), getZ());
        if (chunk == null && load()) {
            chunk = NmsMode.chunk(getWorld(), getX(), getZ());
        }
        return (net.minecraft.world.level.chunk.ChunkAccess) chunk;
    }
}
