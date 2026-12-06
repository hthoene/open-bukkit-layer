// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.antixray;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Paper's anti-xray of a level ({@code Level.chunkPacketBlockController}), which plugins that
 * write chunk packets themselves (view distance extenders) ask before they encode a chunk.
 * Soulshale has no Paper anti-xray: every level has {@link #NO_OPERATION_INSTANCE}, which
 * changes no chunk, as Paper's controller with anti-xray switched off.
 */
public class ChunkPacketBlockController {
    public static final ChunkPacketBlockController NO_OPERATION_INSTANCE = new ChunkPacketBlockController();

    protected ChunkPacketBlockController() {}

    /** The block states a section's palette starts with to hide ores: none. */
    public BlockState[] getPresetBlockStates(Level level, ChunkPos chunkPos, int sectionY) {
        return null;
    }

    /** Whether a chunk packet to a player is obfuscated: never. */
    public boolean shouldModify(ServerPlayer player, LevelChunk chunk) {
        return false;
    }

    /** What the obfuscation of a chunk packet needs: nothing, no packet is obfuscated. */
    public ChunkPacketInfo<BlockState> getChunkPacketInfo(LevelChunk chunk) {
        return null;
    }
}
