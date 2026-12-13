// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.threadedregions;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Compatibility name of an entity's task list behind its scheduler: the tasks waiting for their
 * tick ({@code oneTimeDelayed}, by the server tick they run at) and the ones running now ({@code
 * currentlyExecuting}). The layer runs the tasks on its scheduler and keeps these lists while NMS
 * mode runs, for plugins that count their tasks by reading them (MagicSpells, through {@code
 * MinecraftServer.entitySchedulerTickList}).
 */
public final class EntityScheduler {
    private final ArrayDeque<ScheduledTask> currentlyExecuting = new ArrayDeque<>();
    private final Long2ObjectOpenHashMap<List<ScheduledTask>> oneTimeDelayed = new Long2ObjectOpenHashMap<>();
    private final EntitySchedulerTickList list;

    public EntityScheduler(EntitySchedulerTickList list) {
        this.list = list;
    }

    /** One task of the list: {@code run} is the plugin's task, which runs as a {@code Consumer}. */
    public static final class ScheduledTask {
        private final Consumer<?> run;
        private long deadline;

        public ScheduledTask(Consumer<?> run) {
            this.run = run;
        }
    }

    /** The entities' task lists that have tasks. */
    public static final class EntitySchedulerTickList {
        private final Set<EntityScheduler> schedulers = ConcurrentHashMap.newKeySet();

        public EntityScheduler[] getAllSchedulers() {
            return schedulers.toArray(EntityScheduler[]::new);
        }
    }

    /** Lists {@code task} as waiting for {@code tick}. */
    public synchronized void waiting(ScheduledTask task, long tick) {
        task.deadline = tick;
        List<ScheduledTask> tasks = oneTimeDelayed.get(tick);
        if (tasks == null) {
            tasks = new ArrayList<>();
            oneTimeDelayed.put(tick, tasks);
        }
        tasks.add(task);
        list.schedulers.add(this);
    }

    /** Moves {@code task} from waiting to running. */
    public synchronized void running(ScheduledTask task) {
        unwait(task);
        currentlyExecuting.add(task);
    }

    /** Takes {@code task} off the lists (it ran or was cancelled). */
    public synchronized void done(ScheduledTask task) {
        unwait(task);
        currentlyExecuting.remove(task);
        if (oneTimeDelayed.isEmpty() && currentlyExecuting.isEmpty()) {
            list.schedulers.remove(this);
        }
    }

    private void unwait(ScheduledTask task) {
        List<ScheduledTask> tasks = oneTimeDelayed.get(task.deadline);
        if (tasks != null && tasks.remove(task) && tasks.isEmpty()) {
            oneTimeDelayed.remove(task.deadline);
        }
    }
}
