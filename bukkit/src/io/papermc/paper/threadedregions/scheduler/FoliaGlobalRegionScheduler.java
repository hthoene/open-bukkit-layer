// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.threadedregions.scheduler;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;

/**
 * Compatibility name of the global region scheduler: the layer's ({@code org.openbukkit.VFolia})
 * is one. It lists each task waiting for its tick in {@code tasksByDeadline}, by the server tick it
 * runs at, which plugins read to count their tasks (MagicSpells). The list is kept while NMS mode
 * runs (plugins that read it use Minecraft's internals).
 */
public abstract class FoliaGlobalRegionScheduler implements GlobalRegionScheduler {
    private final Long2ObjectOpenHashMap<List<ScheduledTask>> tasksByDeadline = new Long2ObjectOpenHashMap<>();

    /** Lists {@code task} as waiting for {@code tick}. */
    protected final void waiting(ScheduledTask task, long tick) {
        synchronized (tasksByDeadline) {
            List<ScheduledTask> tasks = tasksByDeadline.get(tick);
            if (tasks == null) {
                tasks = new ArrayList<>();
                tasksByDeadline.put(tick, tasks);
            }
            tasks.add(task);
        }
    }

    /** Takes {@code task} off the list of {@code tick} (it runs now or was cancelled). */
    protected final void notWaiting(ScheduledTask task, long tick) {
        synchronized (tasksByDeadline) {
            List<ScheduledTask> tasks = tasksByDeadline.get(tick);
            if (tasks != null && tasks.remove(task) && tasks.isEmpty()) {
                tasksByDeadline.remove(tick);
            }
        }
    }
}
