// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;

/**
 * The context of the native callback that is running plugin code. Owner-bound host calls
 * (blocks, entity positions) use it. The layer runs with {@code threading = "serialized"}, so
 * one callback runs at a time and plain fields are enough; code that runs outside the layer's
 * lock (the network tap's concurrent packet listener, async tasks) sees no context.
 */
public final class Ctx {
    private Ctx() {}

    /** The running callback's context, or {@link MemorySegment#NULL} outside a callback. */
    private static MemorySegment current = MemorySegment.NULL;

    /**
     * The context of the callback this thread runs, or {@link MemorySegment#NULL} when it runs
     * none (another thread's context is never handed out).
     */
    public static MemorySegment current() {
        return mine() ? current : MemorySegment.NULL;
    }

    /** Enters (or, with {@link MemorySegment#NULL}, leaves) a callback's context on this thread. */
    public static void set(MemorySegment ctx) {
        current = ctx;
        Native.owner = ctx.equals(MemorySegment.NULL) ? null : Thread.currentThread();
    }

    /** Whether this thread runs the current callback, so {@link #current} is its context. */
    public static boolean mine() {
        return Native.owner == Thread.currentThread();
    }

    /**
     * Whether this thread is one of the layer's async tasks outside any callback: owner-bound
     * calls, which Paper allows there, run on the world's owner and wait for it
     * ({@link VScheduler#onWorldAndWait}).
     */
    public static boolean asyncTask() {
        return Thread.currentThread() instanceof VScheduler.AsyncThread && current().address() == 0;
    }

    /** Throws for a failed owner-bound call. */
    public static void check(int status, String what) {
        if (status == SsCore.status.OK) {
            return;
        }
        throw switch (status) {
            case SsCore.status.WRONG_OWNER -> new IllegalStateException(
                    what + ": not allowed from this thread or task (the world is owned by another task)");
            case SsCore.status.NOT_FOUND -> new IllegalStateException(what + ": not loaded or not found");
            default -> new IllegalStateException(what + " failed with status " + status);
        };
    }
}
