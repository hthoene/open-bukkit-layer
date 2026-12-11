// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.openbukkit.jvm.Native;

/**
 * Errors that can repeat on every call (a broken listener throws for each event, a timer task on
 * each run): the first error of a kind (what failed and the cause: its type and where it was
 * thrown) is logged with its full stack trace; its repeats are counted and summarised in one line
 * at most once a minute, so that one broken plugin cannot flood the log. Nothing else changes:
 * the caller goes on as before (the other listeners are still called).
 */
final class RepeatedErrors {
    private static final long SUMMARY_NANOS = 60_000_000_000L;
    /** Kinds kept; beyond them, errors of new kinds are logged in full each time. */
    private static final int MAX_KINDS = 4096;

    private static final ConcurrentHashMap<String, Kind> KINDS = new ConcurrentHashMap<>();

    private RepeatedErrors() {}

    private static final class Kind {
        final AtomicLong repeats = new AtomicLong();
        volatile long since = System.nanoTime();
    }

    /** Logs that {@code what} failed (e.g. {@code Could not pass event X to P}) with {@code t}. */
    static void log(int level, String what, Throwable t) {
        String key = what + '\n' + cause(t);
        Kind kind = KINDS.get(key);
        if (kind == null) {
            if (KINDS.size() >= MAX_KINDS || KINDS.putIfAbsent(key, new Kind()) == null) {
                Native.log(
                        level,
                        what + ": " + Native.trace(t)
                                + (KINDS.size() < MAX_KINDS
                                        ? "(repeats of this error are counted and summarised once a minute)"
                                        : ""));
                return;
            }
            kind = KINDS.get(key);
        }
        long n = kind.repeats.incrementAndGet();
        long now = System.nanoTime();
        long since = kind.since;
        if (now - since >= SUMMARY_NANOS && kind.repeats.compareAndSet(n, 0)) {
            kind.since = now;
            Native.log(
                    level,
                    what + ": the same error (" + t + ") again " + n + " time" + (n == 1 ? "" : "s") + " in the last "
                            + (now - since) / 1_000_000_000L + " s");
        }
    }

    /** The kind of an error: its root cause's type and the place it was thrown. */
    private static String cause(Throwable t) {
        Throwable root = t;
        for (int i = 0; i < 32 && root.getCause() != null && root.getCause() != root; i++) {
            root = root.getCause();
        }
        StackTraceElement[] at = root.getStackTrace();
        return root.getClass().getName() + (at.length > 0 ? " at " + at[0] : "");
    }
}
