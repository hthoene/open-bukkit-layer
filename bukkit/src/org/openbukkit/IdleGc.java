// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/**
 * A full garbage collection while nobody is online, some time after the start and after the
 * last player left (#331): the serial collector keeps the heap it once grew to until a full
 * collection, which the layer's JVM options let shrink it to what the plugins still use. Runs
 * on a short-lived daemon thread; the server's own threads only wait for it if they call into
 * Java meanwhile. {@code -Dopenbukkit.jvm.idle-gc-delay} (seconds, 0 = never) sets the delay.
 *
 * <p>While somebody plays, G1 may keep more free heap ({@code -Dopenbukkit.jvm.heap-free-playing},
 * percent; set by the layer's JVM options unless the operator chose a ratio): with the idle ratio
 * it gives heap back at every concurrent cycle, and the plugins then run in a small heap with many
 * more collections. The first join raises the JVM's {@code MaxHeapFreeRatio}; only the collection
 * here, when the server stayed empty for the delay, lowers it again, so a short absence changes
 * nothing. It goes below the ratio of the start then: the fewer collections of the game left more
 * compiled code in memory (each concurrent cycle unloads some), which the smaller heap makes up for.
 *
 * <p>That ratio only keeps G1 from giving heap back. Where the heap stopped growing while what lives
 * in it takes about a third, G1 starts a concurrent cycle every few seconds without an end, since a
 * cycle frees little and leaves the size as it is. When that lasts, {@code MinHeapFreeRatio} goes up
 * for one cycle, which then makes the heap large enough.
 */
final class IdleGc {
    private IdleGc() {}

    /** The property of the old name (#480) in a server's {@code jvm.options} still wins. */
    private static final long DELAY_MS =
            Long.getLong("openbukkit.jvm.idle-gc-delay", Long.getLong("openbukkit.jvm.idle-gc-delay", 0)) * 1000;
    /** How long no plugin generator may have run before the collection. */
    private static final long GENERATION_QUIET_MS = 15_000;

    /** The free heap in percent while somebody plays; 0: the same as while nobody does. */
    private static final int FREE_PLAYING = Integer.getInteger("openbukkit.jvm.heap-free-playing", 0);
    /** The free heap in percent once the server is empty again (not below {@code MinHeapFreeRatio}, 20). */
    private static final int FREE_EMPTY = 25;
    /** How long the server stays empty before the ratio falls, where the collection is off. */
    private static final long EMPTY_MS = DELAY_MS > 0 ? DELAY_MS : 60_000;

    /** Whether the heap may keep {@link #FREE_PLAYING} percent free: from a join until the server was empty for the delay. */
    private static boolean playing;

    /** The least free heap in percent that one cycle makes when they do not end: G1 starts them below about 67. */
    private static final int FREE_GROWN = 70;
    /** How long cycles are counted at a time; two such times in a row with {@link #BUSY_COUNT} make the heap grow. */
    private static final long WATCH_MS = 20_000;
    /** Two cycles: the JVM counts both pauses of each (remark and cleanup). */
    private static final int BUSY_COUNT = 4;

    /** Counts the times somebody began to play; a watching thread ends with its own. */
    private static int session;

    private static boolean pending;
    /** When the pending collection runs ({@link System#currentTimeMillis}). */
    private static long due;

    /**
     * Collects after the delay if then nobody is online; a call while one is pending moves it
     * to the delay after this call (NMS mode released heap meanwhile).
     */
    static synchronized void schedule(VServer server) {
        if (DELAY_MS <= 0 && !playing) {
            return;
        }
        due = System.currentTimeMillis() + EMPTY_MS;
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
                    boolean lower;
                    synchronized (IdleGc.class) {
                        if (!server.players.isEmpty()) {
                            return;
                        }
                        lower = playing;
                        playing = false;
                    }
                    if (lower) {
                        applyRatio();
                    }
                    if (DELAY_MS > 0) {
                        System.gc();
                    }
                },
                "Open Bukkit Layer idle GC");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    /** A player is online now; called after the server knows the player. */
    static void joined() {
        if (FREE_PLAYING <= 0) {
            return;
        }
        int mine;
        synchronized (IdleGc.class) {
            if (playing) {
                return;
            }
            playing = true;
            mine = ++session;
        }
        // the first use loads the JVM's management classes: not on the joining player's tick
        Thread thread = new Thread(
                () -> {
                    applyRatio();
                    watch(mine);
                },
                "Open Bukkit Layer heap ratio");
        thread.setDaemon(true);
        thread.start();
    }

    /** Lets the heap grow when G1's concurrent cycles do not end, while this session lasts. */
    private static void watch(int mine) {
        try {
            var cycles = java.lang.management.ManagementFactory.getGarbageCollectorMXBeans().stream()
                    .filter(bean -> bean.getName().equals("G1 Concurrent GC"))
                    .findFirst()
                    .orElse(null);
            if (cycles == null) {
                return;
            }
            long before = cycles.getCollectionCount();
            boolean busy = false;
            while (true) {
                Thread.sleep(WATCH_MS);
                long count = cycles.getCollectionCount();
                long more = count - before;
                before = count;
                // with the lock: the ratio of the empty server is lower than the raised one
                synchronized (APPLYING) {
                    synchronized (IdleGc.class) {
                        if (!playing || session != mine) {
                            return;
                        }
                    }
                    if (usualLeast != null) {
                        if (more >= 2) {
                            usualLeast();
                            busy = false;
                        }
                    } else if (more < BUSY_COUNT) {
                        busy = false;
                    } else if (!busy) {
                        busy = true;
                    } else {
                        raiseLeast();
                    }
                }
            }
        } catch (InterruptedException | RuntimeException | LinkageError e) {
            // without the bean or the flag the heap keeps the size G1 gives it
        }
    }

    private static final Object APPLYING = new Object();
    /** The JVM's own {@code MinHeapFreeRatio} while it is raised, else null; with the lock {@link #APPLYING}. */
    private static String usualLeast;

    /** Makes the next cycle give the heap {@link #FREE_GROWN} percent of free space. */
    static void raiseLeast() {
        String usual = jvm().getVMOption("MinHeapFreeRatio").getValue();
        jvm().setVMOption("MinHeapFreeRatio", String.valueOf(FREE_GROWN));
        usualLeast = usual;
    }

    /** Takes back a raised {@code MinHeapFreeRatio}. */
    static void usualLeast() {
        if (usualLeast != null) {
            jvm().setVMOption("MinHeapFreeRatio", usualLeast);
            usualLeast = null;
        }
    }

    private static com.sun.management.HotSpotDiagnosticMXBean jvm() {
        return java.lang.management.ManagementFactory.getPlatformMXBean(
                com.sun.management.HotSpotDiagnosticMXBean.class);
    }

    private static void applyRatio() {
        // one after the other, each with the state of its moment: the last one is right
        synchronized (APPLYING) {
            boolean now;
            synchronized (IdleGc.class) {
                now = playing;
            }
            if (!now) {
                usualLeast(); // first: the JVM refuses a largest ratio below the least one
            }
            freeHeap(now ? FREE_PLAYING : FREE_EMPTY);
        }
    }

    /** Sets the JVM's {@code MaxHeapFreeRatio}, which its collectors read at each resize. */
    static void freeHeap(int percent) {
        try {
            jvm().setVMOption("MaxHeapFreeRatio", String.valueOf(percent));
        } catch (RuntimeException | LinkageError e) {
            // a JVM without the flag keeps the ratio it has
        }
    }
}
