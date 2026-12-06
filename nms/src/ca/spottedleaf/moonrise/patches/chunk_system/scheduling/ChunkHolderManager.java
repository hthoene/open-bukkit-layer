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

    /** The holder of a chunk by its key ({@code x & 0xFFFFFFFF | z << 32}): none, as {@link #getChunkHolder(int, int)}. */
    public NewChunkHolder getChunkHolder(long chunkKey) {
        return null;
    }

    /** Unloads the chunks without tickets: the server does that by itself. */
    public void processUnloads() {}

    /**
     * A ticket at a level that keeps a chunk in memory without making it accessible (Iris
     * retains its pregenerated chunks so): not added, the server keeps the chunks a generation
     * needs by itself.
     */
    public <T> boolean addTicketAtLevel(TicketType type, int chunkX, int chunkZ, int level, T identifier) {
        return false;
    }

    /** Removes such a ticket: there is none. */
    public <T> boolean removeTicketAtLevel(TicketType type, int chunkX, int chunkZ, int level, T identifier) {
        return false;
    }
}
