// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/**
 * A full garbage collection while nobody is online, some time after the start and after the
 * last player left (#331): the serial collector keeps the heap it once grew to until a full
 * collection, which the layer's JVM options let shrink it to what the plugins still use. Runs
 * on a short-lived daemon thread; the server's own threads only wait for it if they call into
 * Java meanwhile. {@code -Dopenbukkit.jvm.idle-gc-delay} (seconds, 0 = never) sets the delay.
 */
final class IdleGc {
    private IdleGc() {}

    /** The property of the old name (#480) in a server's {@code jvm.options} still wins. */
    private static final long DELAY_MS =
            Long.getLong("openbukkit.jvm.idle-gc-delay", Long.getLong("openbukkit.jvm.idle-gc-delay", 0)) * 1000;
    /** How long no plugin generator may have run before the collection. */
    private static final long GENERATION_QUIET_MS = 15_000;

    private static boolean pending;
    /** When the pending collection runs ({@link System#currentTimeMillis}). */
    private static long due;

    /**
     * Collects after the delay if then nobody is online; a call while one is pending moves it
     * to the delay after this call (NMS mode released heap meanwhile).
     */
    static synchronized void schedule(VServer server) {
        if (DELAY_MS <= 0) {
            return;
        }
        due = System.currentTimeMillis() + DELAY_MS;
        if (pending) {
            return;
        }
        pending = true;
        Thread thread = new Thread(
                () -> {
                    try {
                        while (true) {
                            long wait;
                            synchronized (IdleGc.class) {
                                wait = due - System.currentTimeMillis();
                                if (wait <= 0 && Generators.busy(GENERATION_QUIET_MS)) {
                                    // not while a world is generated: the heap it shrinks grows again at
                                    // once, and the collection stops the generation (#700)
                                    due = System.currentTimeMillis() + GENERATION_QUIET_MS;
                                    wait = GENERATION_QUIET_MS;
                                } else if (wait <= 0) {
                                    pending = false;
                                    break;
                                }
                            }
                            Thread.sleep(wait);
                        }
                    } catch (InterruptedException e) {
                        synchronized (IdleGc.class) {
                            pending = false;
                        }
                        return;
                    }
                    if (server.players.isEmpty()) {
                        System.gc();
                    }
                },
                "Open Bukkit Layer idle GC");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }
}
