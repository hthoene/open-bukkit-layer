// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.chunk_system.scheduling;

/**
 * Paper's chunk system of a level ({@code ServerLevel.moonrise$getChunkTaskScheduler()}), as far
 * as plugins reach it (Iris saves and unloads its pregenerated chunks through it). Soulshale
 * loads, saves and unloads chunks itself, so its chunk holders are not exposed.
 */
public final class ChunkTaskScheduler {
    private static final ChunkTaskScheduler SHARED = new ChunkTaskScheduler();

    public final ChunkHolderManager chunkHolderManager = new ChunkHolderManager();

    private ChunkTaskScheduler() {}

    /** The scheduler of {@code level}: one for all, nothing in it is per level. */
    public static ChunkTaskScheduler of(Object level) {
        return SHARED;
    }
}
