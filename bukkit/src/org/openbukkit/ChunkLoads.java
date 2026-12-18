// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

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
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * The chunk loads of {@code World.getChunkAtAsync} in one world, without blocking it: a chunk
 * request lets the server load or generate the chunk in its parallel chunk pipeline, like the
 * chunks of its players. When it ended, a task on the global owner runs its callbacks as soon as
 * the server is between ticks (as Paper's main thread does): before the world's next tick, so
 * the chunk is still loaded (a chunk without tickets unloads a tick later at the earliest).
 * Chunk pregenerators such as Chunky so use every core, and their next requests start between
 * ticks too. A server without chunk requests loads each chunk synchronously instead.
 *
 * <p>Requests may come from any thread; everything else runs on the global owner (the server
 * thread between the worlds' ticks, with every world lent), which also runs while an empty
 * server pauses: a request resumes it, and open requests keep it from pausing. The layer holds
 * one server ticket per chunk for all its plugins ({@link VChunk#addPluginChunkTicket}); loads
 * take no ticket.
 */
final class ChunkLoads {
    private static final Map<Integer, ChunkLoads> WORLDS = new ConcurrentHashMap<>();
    /** Completes chunk captures off the worlds' owners (the host may wait for storage there). */
    static final java.util.concurrent.Executor CHUNK_READS = java.util.concurrent.Executors.newFixedThreadPool(
            Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)), r -> {
                Thread t = new Thread(r, "Open Bukkit Layer chunk reads");
                t.setDaemon(true);
                return t;
            });
    /** Runs on a world's owner when one of the layer's chunk requests ended. */
    private static final MemorySegment ENDED = Native.upcall(ChunkLoads.class, "ended", SoulScheduler.Fn.TaskFn);
    /** The open chunk requests by token. */
    private static final Map<Long, Token> TOKENS = new ConcurrentHashMap<>();

    private static final java.util.concurrent.atomic.AtomicLong TOKEN_IDS =
            new java.util.concurrent.atomic.AtomicLong();

    private record Request(VWorld world, int x, int z, boolean generate, CompletableFuture<org.bukkit.Chunk> result) {
        void loaded() {
            result.complete(VChunk.create(world, x, z));
        }
    }

    private record StateCheck(VWorld world, int x, int z, CompletableFuture<ChunkGenerationState> result) {}

    /** An open chunk request of a world. */
    private record Token(ChunkLoads loads, int x, int z) {}

    /** A chunk request that ended: whether its chunk is loaded. */
    private record Ended(long key, boolean loaded, RuntimeException error) {}

    /** A chunk waiting for its request, with the callbacks to run. */
    private static final class Load {
        final List<Request> requests = new ArrayList<>(1);
        /** Whether the request generates the chunk. */
        final boolean generate;

        Load(boolean generate) {
            this.generate = generate;
        }
    }

    private final int world;
    private final ConcurrentLinkedQueue<Request> inbox = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<StateCheck> checks = new ConcurrentLinkedQueue<>();
    /** Requests that ended on the world's owner, for the global owner. */
    private final ConcurrentLinkedQueue<Ended> ended = new ConcurrentLinkedQueue<>();

    private final AtomicBoolean scheduled = new AtomicBoolean();
    /** Chunks waiting for their request with the callbacks to run (the global owner, or the world while it ticks). */
    private final Map<Long, Load> waiting = new HashMap<>();
    /** Chunks with plugin tickets and the plugins holding them (the global owner, or the world while it ticks). */
    private final Map<Long, Set<org.bukkit.plugin.Plugin>> pluginTickets = new HashMap<>();

    private ChunkLoads(int world) {
        this.world = world;
    }

    private static ChunkLoads of(int world) {
        return WORLDS.computeIfAbsent(world, ChunkLoads::new);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    static CompletableFuture<org.bukkit.Chunk> request(VWorld world, int x, int z, boolean generate) {
        var result = new CompletableFuture<org.bukkit.Chunk>();
        enqueue(world, x, z, generate, result);
        return result;
    }

    static void callback(
            VWorld world,
            int x,
            int z,
            boolean generate,
            java.util.function.Consumer<? super org.bukkit.Chunk> callback) {
        var result = new CompletableFuture<org.bukkit.Chunk>();
        result.thenAccept(callback).exceptionally(e -> {
            RepeatedErrors.log(SoulCore.log_level.ERROR, "Chunk load or callback failed at " + x + ", " + z, e);
            return null;
        });
        enqueue(world, x, z, generate, result);
    }

    static void enqueue(VWorld world, int x, int z, boolean generate, CompletableFuture<org.bukkit.Chunk> result) {
        ChunkLoads loads = of(world.id);
        loads.inbox.add(new Request(world, x, z, generate, result));
        loads.schedule();
    }

    /**
     * A plugin adds (or removes) its ticket on a chunk: true when the plugin's ticket was added
     * (removed), false when it already held one (held none) or the server refuses it. The
     * layer's server ticket stays while any plugin holds one.
     */
    static boolean pluginTicket(VWorld world, int x, int z, org.bukkit.plugin.Plugin plugin, boolean add) {
        // as Paper: adding checks its argument, removing dereferences it
        if (plugin == null && add) {
            throw new IllegalArgumentException("null plugin");
        }
        java.util.Objects.requireNonNull(plugin, "plugin");
        ChunkLoads loads = of(world.id);
        long key = key(x, z);
        Set<org.bukkit.plugin.Plugin> holders = loads.pluginTickets.get(key);
        if (add) {
            if (holders != null) {
                return holders.add(plugin);
            }
            if (ticket(world.id, x, z, true) != SoulCore.status.OK) {
                return false;
            }
            holders = new HashSet<>(2);
            holders.add(plugin);
            loads.pluginTickets.put(key, holders);
            return true;
        }
        if (!loads.release(key, holders, plugin)) return false;
        if (holders.isEmpty()) loads.pluginTickets.remove(key);
        return true;
    }

    private boolean release(long key, Set<org.bukkit.plugin.Plugin> holders, org.bukkit.plugin.Plugin plugin) {
        if (holders == null || !holders.contains(plugin)) return false;
        if (holders.size() == 1 && ticket(world, (int) (key >> 32), (int) key, false) != SoulCore.status.OK) {
            return false;
        }
        return holders.remove(plugin);
    }

    /** The plugins holding a ticket on a chunk. */
    static Set<org.bukkit.plugin.Plugin> pluginTickets(VWorld world, int x, int z) {
        Set<org.bukkit.plugin.Plugin> holders = of(world.id).pluginTickets.get(key(x, z));
        return holders == null ? Set.of() : Set.copyOf(holders);
    }

    /** The chunks of a world each plugin holds a ticket on, as Paper's {@code World.getPluginChunkTickets}. */
    static Map<org.bukkit.plugin.Plugin, java.util.Collection<org.bukkit.Chunk>> pluginTickets(VWorld world) {
        Map<org.bukkit.plugin.Plugin, java.util.Collection<org.bukkit.Chunk>> out = new HashMap<>();
        for (var e : of(world.id).pluginTickets.entrySet()) {
            org.bukkit.Chunk chunk = VChunk.create(world, (int) (e.getKey() >> 32), (int) (long) e.getKey());
            for (org.bukkit.plugin.Plugin p : e.getValue()) {
                out.computeIfAbsent(p, k -> new ArrayList<>()).add(chunk);
            }
        }
        return out;
    }

    /** Removes every ticket a plugin holds in a world (all worlds for {@code world == null}), as when it is disabled. */
    static void dropPlugin(VWorld world, org.bukkit.plugin.Plugin plugin) {
        for (ChunkLoads loads : WORLDS.values()) {
            if (world != null && loads.world != world.id) {
                continue;
            }
            for (Iterator<Map.Entry<Long, Set<org.bukkit.plugin.Plugin>>> it =
                            loads.pluginTickets.entrySet().iterator();
                    it.hasNext(); ) {
                var e = it.next();
                if (e.getValue().contains(plugin)) {
                    if (!loads.release(e.getKey(), e.getValue(), plugin)) {
                        throw new IllegalStateException("Cannot release plugin chunk ticket");
                    }
                    if (e.getValue().isEmpty()) it.remove();
                }
            }
        }
    }

    private static int ticket(int world, int x, int z, boolean add) {
        Native.scratch();
        return SoulChunks.set_ticket(Ctx.current(), Api.world(world), x, z, add ? 1 : 0);
    }

    /** Asks for a pump as soon as the server is between ticks. */
    private void schedule() {
        if (scheduled.compareAndSet(false, true)) {
            try {
                ((VServer) org.bukkit.Bukkit.getServer()).scheduler.betweenTicks(this::pump);
            } catch (RuntimeException e) {
                scheduled.set(false);
                for (Request r; (r = inbox.poll()) != null; ) r.result.completeExceptionally(e);
                for (StateCheck c; (c = checks.poll()) != null; ) c.result.completeExceptionally(e);
            }
        }
    }

    /**
     * Runs on the global owner between ticks while requests come in or end: runs the callbacks of
     * the ended requests and starts the new ones.
     */
    private void pump() {
        scheduled.set(false);
        for (Ended e; (e = ended.poll()) != null; ) finish(e);
        for (StateCheck c; (c = checks.poll()) != null; ) {
            try {
                check(c);
            } catch (RuntimeException e) {
                c.result.completeExceptionally(e);
            }
        }
        for (Request r; (r = inbox.poll()) != null; ) {
            if (r.result.isDone()) continue;
            try {
                start(r);
            } catch (RuntimeException e) {
                r.result.completeExceptionally(e);
            }
        }
        if (!inbox.isEmpty() || !checks.isEmpty() || !ended.isEmpty()) {
            schedule();
        }
    }

    /** Starts a load: done at once for a loaded chunk, else with the chunk's request. */
    private void start(Request r) {
        long key = key(r.x, r.z);
        if (loaded(r.x, r.z)) {
            r.loaded();
            return;
        }
        Load load = waiting.get(key);
        if (load != null) {
            load.requests.add(r);
            return;
        }
        if (!request(r.x, r.z, r.generate)) {
            if (!r.generate && !r.world.isChunkGenerated(r.x, r.z)) {
                r.result.complete(null);
                return;
            }
            if (!NativeAccess.loadChunk(world, r.x, r.z) || !loaded(r.x, r.z)) {
                throw new IllegalStateException("Chunk load failed at " + r.x + ", " + r.z);
            }
            r.loaded();
            return;
        }
        load = new Load(r.generate);
        load.requests.add(r);
        waiting.put(key, load);
    }

    /** Asks the server for a chunk; false when it has no chunk requests or refuses this one. */
    private boolean request(int x, int z, boolean generate) {
        long token = TOKEN_IDS.incrementAndGet();
        TOKENS.put(token, new Token(this, x, z));
        var s = Native.scratch();
        MemorySegment spec = s.alloc(SoulChunks.ChunkRequestSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, SoulChunks.ChunkRequestSpec.size, (int) SoulChunks.ChunkRequestSpec.SIZE);
        spec.set(ADDRESS, SoulChunks.ChunkRequestSpec.run, ENDED);
        spec.set(ADDRESS, SoulChunks.ChunkRequestSpec.user, MemorySegment.ofAddress(token));
        MemorySegment out = s.alloc(8);
        int flags = generate ? SoulChunks.chunk_request_flag.GENERATE : 0;
        int status;
        try {
            status = SoulChunks.request(Native.plugin, Api.world(world), x, z, flags, spec, out);
        } catch (UnsupportedOperationException e) {
            status = SoulCore.status.UNSUPPORTED;
        }
        if (status != SoulCore.status.OK) {
            TOKENS.remove(token);
            return false;
        }
        return true;
    }

    /** A chunk request ended, on the world's owner while the request still holds the chunk. */
    private static int ended(MemorySegment user, MemorySegment ctx) {
        Token t = TOKENS.remove(user.address());
        if (t == null) {
            return SoulCore.status.OK;
        }
        long key = key(t.x, t.z);
        MemorySegment previous = Ctx.current();
        Ctx.set(ctx);
        Native.epoch++;
        try {
            t.loads.ended.add(new Ended(key, t.loads.loaded(t.x, t.z), null));
        } catch (RuntimeException e) {
            t.loads.ended.add(new Ended(key, false, e));
        } finally {
            Ctx.set(previous);
            Native.epoch++;
        }
        t.loads.schedule();
        return SoulCore.status.OK;
    }

    /**
     * Runs the callbacks of a chunk whose request ended. A chunk that is not loaded completes
     * with null when it was never generated; requests that would generate it start again when
     * the ended request did not generate.
     */
    private void finish(Ended e) {
        Load load = waiting.remove(e.key);
        if (load == null) return;
        for (Request r : load.requests) {
            try {
                complete(r, e, load.generate);
            } catch (RuntimeException failed) {
                r.result.completeExceptionally(failed);
            }
        }
    }

    /** Completes one request of an ended chunk request (or starts it again, see {@link #finish}). */
    private void complete(Request r, Ended e, boolean generated) {
        if (e.error != null) {
            r.result.completeExceptionally(e.error);
        } else if (e.loaded) {
            r.loaded();
        } else if (!r.generate) {
            r.result.complete(null);
        } else if (!generated) {
            inbox.add(r);
        } else {
            r.result.completeExceptionally(new IllegalStateException("Chunk load failed at " + r.x + ", " + r.z));
        }
    }

    private boolean loaded(int x, int z) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(SoulChunks.state(Ctx.current(), Api.world(world), x, z, out), "Chunk state");
        return out.get(java.lang.foreign.ValueLayout.JAVA_INT, 0) != SoulChunks.chunk_state.UNLOADED;
    }

    /**
     * Paper's chunk generation state: generated for a full chunk (loaded, or saved full),
     * partial for one saved during its generation, not generated for one never saved. Read from
     * the chunk's saved record off the world's thread, in either world format.
     */
    static CompletableFuture<ChunkGenerationState> generationState(VWorld world, int x, int z) {
        var result = new CompletableFuture<ChunkGenerationState>();
        ChunkLoads loads = of(world.id);
        loads.checks.add(new StateCheck(world, x, z, result));
        loads.schedule();
        return result;
    }

    private void check(StateCheck c) {
        if (loaded(c.x, c.z)) {
            c.result.complete(ChunkGenerationState.GENERATED);
            return;
        }
        read(c.world, c.x, c.z, ChunkLoads::state, c.result);
    }

    static <T> void read(
            VWorld world, int x, int z, java.util.function.Function<byte[], T> decode, CompletableFuture<T> result) {
        try {
            long handle = NativeAccess.chunkCapture(world, x, z);
            CHUNK_READS.execute(() -> {
                try {
                    result.complete(decode.apply(NativeAccess.chunkCaptureNbt(handle)));
                } catch (RuntimeException | Error e) {
                    result.completeExceptionally(e);
                }
            });
        } catch (RuntimeException e) {
            result.completeExceptionally(e);
        }
    }

    /** {@link #generationState} for a caller that waits: on the world's owner it reads the record itself. */
    static ChunkGenerationState generationStateNow(VWorld world, int x, int z) {
        if (Ctx.asyncTask())
            return Layer.server.scheduler.onWorldAndWait(world.id, () -> generationStateNow(world, x, z));
        if (world.isChunkLoaded(x, z)) return ChunkGenerationState.GENERATED;
        var result = new CompletableFuture<ChunkGenerationState>();
        read(world, x, z, ChunkLoads::state, result);
        return result.join();
    }

    static long inhabitedTime(VWorld world, int x, int z) {
        if (Ctx.asyncTask()) return Layer.server.scheduler.onWorldAndWait(world.id, () -> inhabitedTime(world, x, z));
        var result = new CompletableFuture<Long>();
        read(world, x, z, ChunkLoads::inhabitedTime, result);
        return result.join();
    }

    private static long inhabitedTime(byte[] nbt) {
        if (nbt == null) return 0L;
        try {
            return topLevelLong(new DataInputStream(new ByteArrayInputStream(nbt)), "InhabitedTime");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The required long entry of the root compound. */
    private static long topLevelLong(DataInputStream in, String name) throws IOException {
        if (in.readByte() != 10) {
            throw new IOException("Invalid chunk root");
        }
        in.skipNBytes(in.readUnsignedShort());
        for (int type; (type = in.readByte()) != 0; ) {
            String key = in.readUTF();
            if (type == 4 && key.equals(name)) {
                return in.readLong();
            }
            skip(in, type);
        }
        throw new IOException("Missing " + name);
    }

    /** The state of a saved chunk record (Vanilla's chunk NBT; null when never saved). */
    private static ChunkGenerationState state(byte[] nbt) {
        if (nbt == null) {
            return ChunkGenerationState.NOT_GENERATED;
        }
        String status;
        try {
            status = chunkStatus(new DataInputStream(new ByteArrayInputStream(nbt)));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return switch (status.startsWith("minecraft:") ? status.substring(10) : status) {
            case "full" -> ChunkGenerationState.GENERATED;
            case "empty",
                    "structure_starts",
                    "structure_references",
                    "noise_biomes",
                    "biomes",
                    "terrain",
                    "features",
                    "initialize_light",
                    "light",
                    "spawn" -> ChunkGenerationState.PARTIAL;
            default -> throw new IllegalStateException("Unknown chunk status " + status);
        };
    }

    private static String chunkStatus(DataInputStream in) throws IOException {
        if (in.readByte() != 10) throw new IOException("Invalid chunk root");
        in.skipNBytes(in.readUnsignedShort());
        String legacy = null;
        for (int type; (type = in.readByte()) != 0; ) {
            String key = in.readUTF();
            if (key.equals("status")) {
                if (type != 8) throw new IOException("Invalid chunk status");
                return in.readUTF();
            }
            if (type == 8 && key.equals("Status")) legacy = in.readUTF();
            else skip(in, type);
        }
        if (legacy == null) throw new IOException("Missing chunk status");
        return legacy;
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
}
