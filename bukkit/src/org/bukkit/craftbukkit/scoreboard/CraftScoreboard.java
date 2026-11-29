// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.scoreboard;

import dev.vanillite.bukkit.NmsMode;
import org.bukkit.scoreboard.Scoreboard;

/**
 * Compatibility name of the main scoreboard: {@link #getHandle()} is the shadow server's
 * scoreboard (NMS mode). Changes there stay in the shadow server; the Bukkit API changes
 * Vanillite's scoreboard.
 */
public abstract class CraftScoreboard implements Scoreboard {
    protected CraftScoreboard() {}

    public net.minecraft.world.scores.Scoreboard getHandle() {
        NmsMode.require("CraftScoreboard.getHandle");
        return ((net.minecraft.server.MinecraftServer) NmsMode.server()).getScoreboard();
    }
}
