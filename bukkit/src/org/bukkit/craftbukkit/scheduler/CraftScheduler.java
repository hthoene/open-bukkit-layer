// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.scheduler;

import org.bukkit.scheduler.BukkitScheduler;

/** Compatibility name of the server's scheduler: plugins tell the server's scheduler by it. */
public abstract class CraftScheduler implements BukkitScheduler {
    protected CraftScheduler() {}
}
