// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.common;

import ca.spottedleaf.concurrentutil.util.Priority;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Paper's hooks into its chunk system, as far as plugins call them (BetterView loads the chunks
 * beyond the view distance with {@link #scheduleChunkLoad}).
 */
public interface PlatformHooks {
    static PlatformHooks get() {
        return Shadow.INSTANCE;
    }

    /**
     * Loads a chunk (generates it when {@code gen}) and calls {@code onComplete} on the server
     * thread with it, null when it does not exist and is not generated. Soulshale loads the chunk
     * and hands over a copy of it: the server's chunk stays the server's.
     */
    void scheduleChunkLoad(
            ServerLevel level,
            int chunkX,
            int chunkZ,
            boolean gen,
            ChunkStatus toStatus,
            boolean addTicket,
            Priority priority,
            Consumer<ChunkAccess> onComplete);

    /** The hooks on Soulshale. */
    final class Shadow implements PlatformHooks {
        static final Shadow INSTANCE = new Shadow();

        private Shadow() {}

        @Override
        public void scheduleChunkLoad(
                ServerLevel level,
                int chunkX,
                int chunkZ,
                boolean gen,
                ChunkStatus toStatus,
                boolean addTicket,
                Priority priority,
                Consumer<ChunkAccess> onComplete) {
            org.openbukkit.nms.PaperChunks.load(level, chunkX, chunkZ, gen, onComplete);
        }
    }
}
