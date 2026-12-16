// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.foreign.MemorySegment;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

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

    /** The thread that loads the plugins (constructors, bootstrappers, {@code onLoad}); null otherwise. */
    private static volatile Thread loading;

    /** Marks this thread as the one loading the plugins, or with false, no thread. */
    static void loading(boolean on) {
        loading = on ? Thread.currentThread() : null;
    }

    /**
     * Whether this thread is the server's main thread as plugins see it ({@code Bukkit.isPrimaryThread}):
     * it runs a callback, or it loads the plugins, which Paper does on its main thread
     * (ProtocolLib registers the packet types it meets in {@code onLoad} at once there, and
     * schedules them otherwise).
     */
    public static boolean primary() {
        return !current().equals(MemorySegment.NULL) || loading == Thread.currentThread();
    }

    /** Whether this thread runs the current callback, so {@link #current} is its context. */
    public static boolean mine() {
        return Native.owner == Thread.currentThread();
    }

    /**
     * Whether this thread is one of the layer's async tasks or another thread Java started (a
     * plugin's executor, {@code CompletableFuture.supplyAsync}) outside any callback: owner-bound
     * calls, which Paper allows there, run on the world's owner and wait for it
     * ({@link VScheduler#onWorldAndWait}). The server's own threads (worlds, network, world
     * generation) never wait there: they may be what the owner waits for.
     */
    public static boolean asyncTask() {
        return !mine() && (Thread.currentThread() instanceof VScheduler.AsyncThread || STARTED_BY_JAVA.get());
    }

    /**
     * Per thread: whether Java started it (its first frame is a {@link Thread}'s {@code run} or
     * the JDK's), not the server calling in (whose first frame is the layer's callback).
     */
    private static final ThreadLocal<Boolean> STARTED_BY_JAVA =
            ThreadLocal.withInitial(() -> StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                    .walk(s -> s.reduce((a, b) -> b))
                    .map(f -> Thread.class.isAssignableFrom(f.getDeclaringClass())
                            || f.getClassName().startsWith("java.")
                            || f.getClassName().startsWith("jdk."))
                    .orElse(false));

    static boolean found(int status, String what) {
        if (status == SoulCore.status.NOT_FOUND) return false;
        check(status, what);
        return true;
    }

    static java.util.List<String> strings(java.util.function.Function<MemorySegment, Integer> call, String what) {
        Native.scratch();
        java.util.List<String> out = new java.util.ArrayList<>();
        check(Native.forEach(call, item -> out.add(Native.string(item))), what);
        return out;
    }

    /** Throws for a failed owner-bound call. */
    public static void check(int status, String what) {
        if (status == SoulCore.status.OK) {
            return;
        }
        throw switch (status) {
            case SoulCore.status.WRONG_OWNER ->
                new IllegalStateException(
                        what + ": not allowed from this thread or task (the world is owned by another task)");
            case SoulCore.status.NOT_FOUND -> new IllegalStateException(what + ": not loaded or not found");
            case SoulCore.status.UNSUPPORTED -> {
                String message = Native.lastError();
                yield new UnsupportedOperationException(what + " is not supported by this server"
                        + (message == null || message.isEmpty() ? "" : ": " + message));
            }
            default -> {
                String message = Native.lastError();
                yield new IllegalStateException(what + " failed with status " + status
                        + (message == null || message.isEmpty() ? "" : ": " + message));
            }
        };
    }
}
