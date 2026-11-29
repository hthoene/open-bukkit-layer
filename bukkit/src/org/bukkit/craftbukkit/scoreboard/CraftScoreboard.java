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
        // Through Object: returning the ServerScoreboard directly makes the verifier load Mojang's
        // classes when this class is linked, also without NMS mode.
        Object scoreboard = ((net.minecraft.server.MinecraftServer) NmsMode.server()).getScoreboard();
        return (net.minecraft.world.scores.Scoreboard) scoreboard;
    }
}
