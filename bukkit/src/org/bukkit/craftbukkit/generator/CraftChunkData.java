// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.generator;

import org.bukkit.generator.ChunkGenerator;

/**
 * Compatibility name of the chunk data a generator fills (NMS mode): plugins test for it to
 * write into Mojang's chunk directly and otherwise use the API. Soulshale's chunk data is the
 * server's, not a Mojang chunk, so none is of this class and such plugins take the API.
 */
public abstract class CraftChunkData implements ChunkGenerator.ChunkData {
    protected CraftChunkData() {}

    /** Mojang's chunk behind the data. */
    public abstract net.minecraft.world.level.chunk.ChunkAccess getHandle();
}
