// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Paper's hooks a plugin that creates worlds calls after creating one (Worlds) and the chunk
 * refresh of plugins that change what players see of a chunk (CoordinateOffset).
 */
public final class FeatureHooks {
    private FeatureHooks() {}

    /** Starts ticking the entities of a new level: Soulshale ticks the entities of its worlds itself. */
    public static void tickEntityManager(ServerLevel level) {}

    /**
     * Sends the chunk again to the players: Soulshale sends a chunk again to all the players that
     * see it ({@code World.refreshChunk}), with their next chunk batch.
     */
    public static void sendChunkRefreshPackets(List<ServerPlayer> players, LevelChunk chunk) {
        if (players.isEmpty()) {
            return;
        }
        var world = (org.bukkit.World) org.openbukkit.nms.PaperBridge.bukkitWorld(chunk.getLevel());
        world.refreshChunk(chunk.getPos().x(), chunk.getPos().z());
    }
}
