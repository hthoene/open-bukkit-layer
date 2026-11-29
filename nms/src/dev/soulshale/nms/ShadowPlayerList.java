// SPDX-License-Identifier: Apache-2.0
package dev.soulshale.nms;

import java.nio.file.Path;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.entity.player.Player;

/**
 * The shadow server's {@code PlayerList}: its player list and map hold the mirrors of the online
 * players (kept by {@link Mirrors}), so Mojang's own lookups and broadcasts work on them.
 * Statistics and advancements stay with Soulshale; mirrors get empty ones.
 */
final class ShadowPlayerList extends DedicatedPlayerList {
    private ShadowPlayerList() {
        super(null, null, null);
        throw new AssertionError("allocated, never constructed");
    }

    @Override
    public ServerStatsCounter getPlayerStats(Player player) {
        return new ServerStatsCounter(getServer(), Path.of("/nonexistent/soulshale-nms-stats.json"));
    }

    @Override
    public PlayerAdvancements getPlayerAdvancements(ServerPlayer player) {
        return Fields.allocate(PlayerAdvancements.class);
    }

    @Override
    public boolean isOp(net.minecraft.server.players.NameAndId nameAndId) {
        return Nms.host().opLevel(nameAndId.id()) > 0;
    }

    @Override
    public int getMaxPlayers() {
        return Math.max(getPlayerCount(), Nms.maxPlayers());
    }
}
