// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.*;
import io.papermc.paper.world.chunk.ChunkGenerationState;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The chunk loads of {@code World.getChunkAtAsync} in one world, without blocking it: a chunk
 * ticket lets the server load or generate the chunk in its parallel chunk pipeline, like the
 * chunks of its players, and a task on the global owner runs the callbacks of the chunks that
 * are loaded once per tick. Chunk pregenerators such as Chunky so use every core. A server
 * without chunk tickets loads each chunk synchronously instead.
 *
 * <p>Requests may come from any thread; everything else runs on the global owner (the server
 * thread between the worlds' ticks, with every world lent), which also runs while an empty
 * server pauses: a new ticket resumes it, and waiting loads keep it from pausing. The layer
 * holds one server ticket per chunk for all its plugins, so the plugin tickets of
 * {@link VChunk#addPluginChunkTicket} are counted here too: a load never removes a ticket a
 * plugin holds, and a plugin removing its ticket never ends a load.
 */
final class ChunkLoads {
    private static final Map<Integer, ChunkLoads> WORLDS = new ConcurrentHashMap<>();
    /** Completes chunk captures off the worlds' owners (the host may wait for storage there). */
    static final java.util.concurrent.Executor CHUNK_READS = java.util.concurrent.Executors.newFixedThreadPool(
            Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)), r -> {
                Thread t = new Thread(r, "Soulshale chunk reads");
                t.setDaemon(true);
                return t;
            });

    private record Request(int x, int z, Runnable done) {}

    private record StateCheck(int x, int z, CompletableFuture<ChunkGenerationState> result) {}

    private final int world;
    private final ConcurrentLinkedQueue<Request> inbox = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<StateCheck> checks = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean scheduled = new AtomicBoolean();
    /** Chunks waiting for their load with the callbacks to run (the global owner, or the world while it ticks). */
    private final Map<Long, List<Runnable>> waiting = new HashMap<>();
    /** Chunks with plugin tickets (the global owner, or the world while it ticks). */
    private final Set<Long> pluginTickets = new HashSet<>();

    private ChunkLoads(int world) {
        this.world = world;
    }

    private static ChunkLoads of(int world) {
        return WORLDS.computeIfAbsent(world, ChunkLoads::new);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    /** Loads (generating if needed) a chunk and runs {@code done} on the global owner once it is loaded. */
    static void request(VWorld world, int x, int z, Runnable done) {
        ChunkLoads loads = of(world.id);
        loads.inbox.add(new Request(x, z, done));
        loads.schedule();
    }

    /** A plugin adds (or removes) its ticket on a chunk; false when the server refuses it. */
    static boolean pluginTicket(VWorld world, int x, int z, boolean add) {
        ChunkLoads loads = of(world.id);
        long key = key(x, z);
        if (add) {
            boolean ok = loads.waiting.containsKey(key) || ticket(world.id, x, z, true) == SsCore.status.OK;
            if (ok) {
                loads.pluginTickets.add(key);
            }
            return ok;
        }
        if (!loads.pluginTickets.remove(key)) {
            return true;
        }
        return loads.waiting.containsKey(key) || ticket(world.id, x, z, false) == SsCore.status.OK;
    }

    private static int ticket(int world, int x, int z, boolean add) {
        dev.soulshale.jvm.Native.scratch();
        return SsChunks.set_ticket(Ctx.current(), Api.world(world), x, z, add ? 1 : 0);
    }

    private void schedule() {
        if (scheduled.compareAndSet(false, true)) {
            ((VServer) org.bukkit.Bukkit.getServer()).scheduler.onMain(this::pump);
        }
    }

    /** Runs on the global owner once per tick while loads wait. */
    private void pump() {
        scheduled.set(false);
        finishLoaded();
        for (StateCheck c; (c = checks.poll()) != null; ) {
            check(c);
        }
        boolean asked = false;
        for (Request r; (r = inbox.poll()) != null; ) {
            asked |= start(r);
        }
        if (!asked && !waiting.isEmpty()) {
            // Asking again for a chunk this layer already holds changes nothing but tells an
            // empty server that chunk work is going on, so it does not pause meanwhile.
            long key = waiting.keySet().iterator().next();
            ticket(world, (int) (key >> 32), (int) key, true);
        }
        if (!waiting.isEmpty() || !inbox.isEmpty() || !checks.isEmpty()) {
            schedule();
        }
    }

    /** Starts a load; whether it asked the server for a ticket. */
    private boolean start(Request r) {
        long key = key(r.x, r.z);
        List<Runnable> callbacks = waiting.get(key);
        if (callbacks != null) {
            callbacks.add(r.done);
            return false;
        }
        if (loaded(r.x, r.z)) {
            run(r.done);
            return false;
        }
        boolean ticketed;
        try {
            ticketed = pluginTickets.contains(key) || ticket(world, r.x, r.z, true) == SsCore.status.OK;
        } catch (UnsupportedOperationException e) {
            ticketed = false;
        }
        if (!ticketed) {
            // A server without chunk tickets: the world waits for the chunk.
            NativeAccess.loadChunk(world, r.x, r.z);
            run(r.done);
            return false;
        }
        callbacks = new ArrayList<>(1);
        callbacks.add(r.done);
        waiting.put(key, callbacks);
        return true;
    }

    /** Runs the callbacks of the chunks that are loaded now and lets their tickets go. */
    private void finishLoaded() {
        for (Iterator<Map.Entry<Long, List<Runnable>>> it = waiting.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            long key = entry.getKey();
            int x = (int) (key >> 32);
            int z = (int) key;
            if (!loaded(x, z)) {
                continue;
            }
            it.remove();
            for (Runnable done : entry.getValue()) {
                run(done);
            }
            if (!pluginTickets.contains(key)) {
                ticket(world, x, z, false);
            }
        }
    }

    private boolean loaded(int x, int z) {
        return loaded(world, x, z);
    }

    private static boolean loaded(int world, int x, int z) {
        var s = dev.soulshale.jvm.Native.scratch();
        MemorySegment out = s.alloc(4);
        return SsChunks.state(Ctx.current(), Api.world(world), x, z, out) == SsCore.status.OK
                && out.get(java.lang.foreign.ValueLayout.JAVA_INT, 0) != SsChunks.chunk_state.UNLOADED;
    }

    /**
     * Paper's chunk generation state: generated for a full chunk (loaded, or saved full),
     * partial for one saved during its generation, not generated for one never saved. Read from
     * the chunk's saved record off the world's thread, in either world format.
     */
    static CompletableFuture<ChunkGenerationState> generationState(VWorld world, int x, int z) {
        var result = new CompletableFuture<ChunkGenerationState>();
        ChunkLoads loads = of(world.id);
        loads.checks.add(new StateCheck(x, z, result));
        loads.schedule();
        return result;
    }

    private void check(StateCheck c) {
        if (loaded(c.x, c.z)) {
            c.result.complete(ChunkGenerationState.GENERATED);
            return;
        }
        long handle = capture(world, c.x, c.z);
        if (handle == 0) {
            c.result.complete(ChunkGenerationState.NOT_GENERATED);
            return;
        }
        CHUNK_READS.execute(() -> c.result.complete(state(NativeAccess.chunkCaptureNbt(handle))));
    }

    private static long capture(int world, int x, int z) {
        var s = dev.soulshale.jvm.Native.scratch();
        MemorySegment out = s.alloc(8);
        if (SsChunks.capture(Ctx.current(), Api.world(world), x, z, out) != SsCore.status.OK) {
            return 0;
        }
        return out.get(java.lang.foreign.ValueLayout.JAVA_LONG, 0);
    }

    /** {@link #generationState} for a caller that waits: on the world's owner it reads the record itself. */
    static ChunkGenerationState generationStateNow(VWorld world, int x, int z) {
        if (Ctx.current().equals(MemorySegment.NULL)) {
            return generationState(world, x, z).join();
        }
        if (loaded(world.id, x, z)) {
            return ChunkGenerationState.GENERATED;
        }
        long handle = NativeAccess.chunkCapture(world, x, z);
        if (handle == 0) {
            return ChunkGenerationState.NOT_GENERATED;
        }
        return CompletableFuture.supplyAsync(() -> state(NativeAccess.chunkCaptureNbt(handle)), CHUNK_READS).join();
    }

    /** The state of a saved chunk record (Vanilla's chunk NBT; null when never saved). */
    private static ChunkGenerationState state(byte[] nbt) {
        if (nbt == null) {
            return ChunkGenerationState.NOT_GENERATED;
        }
        String status;
        try {
            status = topLevelString(new DataInputStream(new ByteArrayInputStream(nbt)), "Status");
        } catch (IOException e) {
            return ChunkGenerationState.PARTIAL;
        }
        return status == null || status.equals("minecraft:full") || status.equals("full")
                ? ChunkGenerationState.GENERATED
                : ChunkGenerationState.PARTIAL;
    }

    /** A string entry of the root compound of binary NBT, null without one. */
    private static String topLevelString(DataInputStream in, String name) throws IOException {
        if (in.readByte() != 10) {
            return null;
        }
        in.skipNBytes(in.readUnsignedShort());
        for (int type; (type = in.readByte()) != 0; ) {
            String key = in.readUTF();
            if (type == 8 && key.equals(name)) {
                return in.readUTF();
            }
            skip(in, type);
        }
        return null;
    }

    /** Skips the payload of a binary NBT tag. */
    private static void skip(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1 -> in.skipNBytes(1);
            case 2 -> in.skipNBytes(2);
            case 3, 5 -> in.skipNBytes(4);
            case 4, 6 -> in.skipNBytes(8);
            case 7 -> in.skipNBytes(in.readInt());
            case 8 -> in.skipNBytes(in.readUnsignedShort());
            case 9 -> {
                int element = in.readByte();
                for (int i = in.readInt(); i > 0; i--) {
                    skip(in, element);
                }
            }
            case 10 -> {
                for (int t; (t = in.readByte()) != 0; ) {
                    in.skipNBytes(in.readUnsignedShort());
                    skip(in, t);
                }
            }
            case 11 -> in.skipNBytes(4L * in.readInt());
            case 12 -> in.skipNBytes(8L * in.readInt());
            default -> throw new IOException("Unknown NBT tag " + type);
        }
    }

    private static void run(Runnable done) {
        try {
            done.run();
        } catch (Throwable t) {
            dev.soulshale.jvm.Native.log(SsCore.log_level.WARN, "A chunk load callback threw: " + dev.soulshale.jvm.Native.trace(t));
        }
    }
}
