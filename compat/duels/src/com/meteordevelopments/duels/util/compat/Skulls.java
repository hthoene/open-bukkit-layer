// SPDX-License-Identifier: GPL-3.0-only
package com.meteordevelopments.duels.util.compat;

import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * Duels' player heads through the Bukkit API (its CraftBukkit profile field is only for servers
 * before 1.13). Same members as the class it replaces.
 */
public final class Skulls {
    private Skulls() {}

    public static void setProfile(SkullMeta meta, Player player) {
        meta.setOwningPlayer(player);
    }
}
