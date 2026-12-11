// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.chunk_system.scheduling;

/** Paper's holder of one chunk; Soulshale hands none out ({@link ChunkHolderManager#getChunkHolder}). */
public final class NewChunkHolder {
    private NewChunkHolder() {}

    /** Saves the chunk: the server saves its chunks itself. */
    public SaveStat save(boolean unloading) {
        return null;
    }

    /** The holder's chunk once it reached {@code status}; no holder is handed out ({@link ChunkHolderManager}). */
    public net.minecraft.world.level.chunk.ChunkAccess getChunkIfPresent(
            net.minecraft.world.level.chunk.status.ChunkStatus status) {
        return null;
    }

    /** What a save wrote. */
    public record SaveStat(boolean savedChunk, boolean savedEntityChunk, boolean savedPoiChunk) {}
}
