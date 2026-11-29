// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * The chunk map of a shadow level: an empty shell without Mojang's chunk system, there only for
 * its entity trackers ({@link ShadowTracking}). Vanillite decides what a player sees, so every
 * chunk counts as tracked by everyone.
 */
final class ShadowChunkMap extends ChunkMap {
    private ShadowChunkMap() {
        super(null, null, null, null, null, null, null, null, null, null, 0, false);
        throw new AssertionError("allocated, never constructed");
    }

    @Override
    public boolean isChunkTracked(ServerPlayer player, int chunkX, int chunkZ) {
        return true;
    }
}
