// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * The chunk source of a shadow level: a shell without Mojang's chunk system ({@link
 * ShadowTracking} fills in its chunk map). Its chunk lookups answer with Soulshale's loaded
 * chunks, their blocks read at once ({@link ShadowChunk#withBlocks}), from any thread but a
 * Netty event loop (which never waits for a world): anti-xray plugins (Orebfuscator) read the
 * chunks around a chunk packet and around players from their own threads. A changed block goes
 * to the players near it as it is now.
 */
final class ShadowChunkCache extends ServerChunkCache {
    private ShadowChunkCache() {
        super(null, null, null, null, null, null, 0, 0, false, null);
        throw new AssertionError("allocated, never constructed");
    }

    private ShadowLevel shadow() {
        return (ShadowLevel) Fields.get(this, ServerChunkCache.class, "level");
    }

    /** Soulshale's chunk when it is loaded, else (and on a Netty event loop) null. */
    @Override
    public LevelChunk getChunkNow(int x, int z) {
        return ShadowLevel.networkThread() ? null : ShadowChunk.withBlocks(shadow(), x, z);
    }

    /** Only loaded chunks: Soulshale loads and generates its chunks itself. */
    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
        return getChunkNow(x, z);
    }

    @Override
    public CompletableFuture<ChunkResult<ChunkAccess>> getChunkFuture(int x, int z, ChunkStatus status, boolean load) {
        if (ShadowLevel.networkThread()) {
            return CompletableFuture.completedFuture(ChunkResult.error("Cannot read a chunk on the network thread"));
        }
        try {
            ChunkAccess chunk = getChunkNow(x, z);
            return CompletableFuture.completedFuture(
                    chunk != null ? ChunkResult.of(chunk) : ChunkResult.error("Chunk not loaded"));
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    /** Also Paper's {@code isChunkLoaded} (the loader adds it as this). */
    @Override
    public boolean hasChunk(int x, int z) {
        return Nms.host().chunkLoaded(shadow().dimensionName(), x, z);
    }

    /** Sends the block as it is now to the players who see its chunk. */
    @Override
    public void blockChanged(BlockPos pos) {
        Nms.host().resendBlock(shadow().dimensionName(), pos.getX(), pos.getY(), pos.getZ());
    }
}
