// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import org.bukkit.OfflinePlayer;

/** Compatibility name of offline players (Floodgate looks the class up when it starts). */
public abstract class CraftOfflinePlayer implements OfflinePlayer {
    protected CraftOfflinePlayer() {}
}
