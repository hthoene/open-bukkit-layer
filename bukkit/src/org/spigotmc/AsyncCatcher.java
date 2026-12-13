// SPDX-License-Identifier: GPL-3.0-only
package org.spigotmc;

/** Spigot's check that an operation runs on the server thread, as on Paper. */
public class AsyncCatcher {
    /**
     * Throws when called off the server thread, after logging the caller's thread and stack.
     *
     * @throws IllegalStateException {@code "Asynchronous <reason>!"}, as on Paper
     */
    public static void catchOp(String reason) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) {
            org.bukkit.Bukkit.getLogger()
                    .log(
                            java.util.logging.Level.SEVERE,
                            "Thread " + Thread.currentThread().getName() + " failed main thread check: " + reason,
                            new Throwable());
            throw new IllegalStateException("Asynchronous " + reason + "!");
        }
    }
}
