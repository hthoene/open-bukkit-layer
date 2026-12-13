// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.util;

import java.util.concurrent.Executor;
import org.bukkit.Bukkit;
import org.openbukkit.VScheduler;

/** Compatibility name of Paper's server utilities; plugins use its executor of the server thread. */
public final class MCUtil {
    private MCUtil() {}

    /**
     * Runs a task on the server thread: at once when called there, else in the next tick
     * (FastAsyncWorldEdit adds chunk tickets with it).
     */
    public static final Executor MAIN_EXECUTOR = task -> {
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            ((VScheduler) Bukkit.getScheduler()).onMain(task);
        }
    };
}
