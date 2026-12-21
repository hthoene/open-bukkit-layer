// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.serverapi;

import org.bukkit.World;
import org.bukkit.plugin.Plugin;

/**
 * A random-teleport plugin's search: an async task reads {@code getHighestBlockYAt} of columns
 * in chunks that were never generated, one after another. On Paper each read waits for its chunk
 * off the main thread while the world keeps ticking; a world that stands until each chunk is
 * generated runs not even a quarter of the ticks the time of the reads allows.
 */
final class AsyncHeights {
    private static final int COLUMNS = 6;
    private static final long TICK_NANOS = 50_000_000L;
    private final Plugin plugin;
    private volatile String result = "not run";

    AsyncHeights(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Starts the reads, or logs their result. */
    void command(boolean start, World world) {
        if (start) {
            start(world);
        } else {
            plugin.getLogger().info("async heights: " + result);
        }
    }

    private void start(World world) {
        result = "running";
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            long start = System.nanoTime();
            long time = world.getGameTime();
            int read = 0;
            for (int i = 0; i < COLUMNS; i++) {
                if (world.getHighestBlockYAt(4000 + 512 * i, -4000) > world.getMinHeight()) read++;
            }
            long ticks = world.getGameTime() - time;
            long allowed = Math.max(1, (System.nanoTime() - start) / TICK_NANOS);
            result = read + " of " + COLUMNS + " columns, ticking on while loading: " + (ticks * 4 >= allowed) + " ("
                    + ticks + " of " + allowed + " ticks)";
        });
    }
}
