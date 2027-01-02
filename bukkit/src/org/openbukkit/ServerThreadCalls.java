// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulInterop;
import org.openbukkit.jvm.Native;

/**
 * Runs code of a network thread as the server thread: under the layer's lock, in a callback. Only
 * the server may wait for that lock (it lends what the waiting thread holds and breaks cycles), so
 * the layer calls a function of its own ({@code openbukkit:server-thread}) through it.
 */
final class ServerThreadCalls {
    private ServerThreadCalls() {}

    private static final String API = "openbukkit:server-thread";
    private static final AtomicLong IDS = new AtomicLong();
    private static final Map<Long, Call<?>> CALLS = new ConcurrentHashMap<>();
    /** The function's number; 0 while the server has none. */
    private static volatile long function;

    private static MemorySegment answer;

    private static final class Call<T> {
        final Supplier<T> body;
        boolean ran;
        T result;
        Throwable failure;

        Call(Supplier<T> body) {
            this.body = body;
        }

        void run() {
            ran = true;
            try {
                result = body.get();
            } catch (Throwable t) {
                failure = t;
            }
        }
    }

    /** Offers the function once; false on a server without calls between plugins. */
    static synchronized boolean ready() {
        if (function != 0) {
            return true;
        }
        if (!SoulInterop.available()) {
            return false;
        }
        var s = Native.scratch();
        MemorySegment run = s.alloc(SoulInterop.FunctionSpec.SIZE);
        run.set(JAVA_INT, SoulInterop.FunctionSpec.size, (int) SoulInterop.FunctionSpec.SIZE);
        run.set(JAVA_INT, SoulInterop.FunctionSpec.access, SoulInterop.FUNCTION_ACCESS_RESTRICTED);
        run.set(JAVA_INT, SoulInterop.FunctionSpec.flags, SoulInterop.FUNCTION_FLAG_NESTED);
        run.asSlice(SoulInterop.FunctionSpec.name, SoulCore.Str.SIZE).copyFrom(s.str("run"));
        MemorySegment spec = s.alloc(SoulInterop.ApiSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, SoulInterop.ApiSpec.size, (int) SoulInterop.ApiSpec.SIZE);
        spec.asSlice(SoulInterop.ApiSpec.name, SoulCore.Str.SIZE).copyFrom(s.str(API));
        spec.set(JAVA_INT, SoulInterop.ApiSpec.major, 1);
        spec.set(JAVA_INT, SoulInterop.ApiSpec.later, SoulCore.OWNER_GLOBAL);
        spec.asSlice(SoulInterop.ApiSpec.functions, SoulCore.Items.SIZE).copyFrom(s.items(run, 1));
        spec.set(
                ADDRESS,
                SoulInterop.ApiSpec.run,
                Native.upcall(ServerThreadCalls.class, "function", SoulInterop.Fn.FunctionFn));
        MemorySegment out = s.alloc(8);
        int status = SoulInterop.offer(Native.plugin, spec, out);
        if (status == SoulCore.STATUS_OK) {
            status = SoulInterop.find(Native.plugin, s.str(API), 1, 0, s.str("run"), out);
        }
        if (status != SoulCore.STATUS_OK) {
            Native.log(SoulCore.LOG_LEVEL_DEBUG, API + " is not offered: " + Native.lastError());
            return false;
        }
        answer = Native.upcall(
                ServerThreadCalls.class, "answer", FunctionDescriptor.ofVoid(ADDRESS, SoulCore.Bytes.LAYOUT));
        function = out.get(JAVA_LONG, 0);
        return true;
    }

    /**
     * Runs {@code body} once and gives its result: as the server thread, or as it is where the
     * server refuses (it stops, or the lock's holder waits for this thread and cannot nest it).
     */
    static <T> T run(Supplier<T> body) {
        if (function == 0 || Ctx.mine()) {
            return body.get();
        }
        Call<T> call = new Call<>(body);
        long id = IDS.incrementAndGet();
        CALLS.put(id, call);
        try {
            var s = Native.scratch();
            MemorySegment data = s.alloc(8);
            data.set(JAVA_LONG, 0, id);
            MemorySegment record = s.alloc(SoulInterop.CallRequest.SIZE);
            record.fill((byte) 0);
            record.set(JAVA_INT, SoulInterop.CallRequest.size, (int) SoulInterop.CallRequest.SIZE);
            record.set(JAVA_LONG, SoulInterop.CallRequest.function, function);
            record.set(ADDRESS, SoulInterop.CallRequest.data + SoulCore.Bytes.ptr, data);
            record.set(JAVA_LONG, SoulInterop.CallRequest.data + SoulCore.Bytes.len, 8);
            MemorySegment sink = s.alloc(SoulCore.ByteSink.SIZE);
            sink.set(JAVA_INT, SoulCore.ByteSink.size, (int) SoulCore.ByteSink.SIZE);
            sink.set(ADDRESS, SoulCore.ByteSink.state, MemorySegment.NULL);
            sink.set(ADDRESS, SoulCore.ByteSink.write, answer);
            SoulInterop.call(Native.plugin, MemorySegment.NULL, record, sink);
        } finally {
            CALLS.remove(id);
        }
        if (!call.ran) {
            return body.get();
        }
        if (call.failure != null) {
            throw ServerThreadCalls.<RuntimeException>sneaky(call.failure);
        }
        return call.result;
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E sneaky(Throwable t) throws E {
        throw (E) t;
    }

    /** The upcall, under the layer's lock: mostly on the calling thread, else on the lock's holder. */
    @SuppressWarnings("unused")
    private static int function(MemorySegment user, MemorySegment ctx, MemorySegment call, MemorySegment answer) {
        MemorySegment c = call.reinterpret(SoulInterop.FunctionCall.SIZE);
        long length = c.get(JAVA_LONG, SoulInterop.FunctionCall.data + SoulCore.Bytes.len);
        Call<?> mine = length != 8
                ? null
                : CALLS.remove(c.get(ADDRESS, SoulInterop.FunctionCall.data + SoulCore.Bytes.ptr)
                        .reinterpret(8)
                        .get(JAVA_LONG.withByteAlignment(1), 0));
        if (mine == null) {
            return SoulCore.STATUS_INVALID_ARGUMENT;
        }
        MemorySegment previous = Ctx.callback();
        Ctx.set(ctx);
        try {
            mine.run();
        } finally {
            Ctx.set(previous);
        }
        return SoulCore.STATUS_OK;
    }

    /** The function answers nothing; an error's text is of no use here. */
    @SuppressWarnings("unused")
    private static void answer(MemorySegment state, MemorySegment bytes) {}
}
