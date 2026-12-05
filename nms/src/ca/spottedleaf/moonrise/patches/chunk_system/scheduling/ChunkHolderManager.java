// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.chunk_system.scheduling;

import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.TicketType;

/**
 * Paper's chunk holders and tickets. Soulshale keeps no Mojang chunk holders: none is found, so
 * a plugin's save and unload of a chunk leaves it to the server, which saves and unloads chunks
 * nobody uses by itself.
 */
public final class ChunkHolderManager {
    /** The highest (weakest) ticket level that still keeps a chunk loaded. */
    public static final int MAX_TICKET_LEVEL = ChunkLevel.MAX_LEVEL;

    ChunkHolderManager() {}

    /** Applies pending ticket changes: there are none. */
    public boolean processTicketUpdates() {
        return false;
    }

    /** The holder of a chunk: none, the server holds its chunks itself. */
    public NewChunkHolder getChunkHolder(int chunkX, int chunkZ) {
        return null;
    }

    /** Unloads the chunks without tickets: the server does that by itself. */
    public void processUnloads() {}

    public <T> boolean addTicketAtLevel(TicketType type, int chunkX, int chunkZ, int level, T identifier) {
        throw new UnsupportedOperationException("Soulshale: chunk tickets of Paper's chunk system are not supported");
    }

    public <T> boolean removeTicketAtLevel(TicketType type, int chunkX, int chunkZ, int level, T identifier) {
        throw new UnsupportedOperationException("Soulshale: chunk tickets of Paper's chunk system are not supported");
    }
}
