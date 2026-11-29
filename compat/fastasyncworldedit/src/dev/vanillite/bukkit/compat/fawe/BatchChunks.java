// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit.compat.fawe;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

import com.sk89q.worldedit.world.block.BlockTypesCache;
import dev.vanillite.bukkit.Ctx;
import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

/**
 * Whole chunk sections through the server's batch block functions ({@code chunk_read},
 * {@code chunk_write}): FAWE's threads call them directly, the server runs them on the world's
 * owner between its ticks; a callback that owns the world runs them at once.
 */
final class BatchChunks {
    private BatchChunks() {}

    static final int NO_BLOCK = -1;
    private static final int VOLUME = 4096;
    private static final int BIOMES = 64;

    /** What a read returns: FAWE ordinals and server biome ids per section, block entities as binary NBT. */
    record Snapshot(char[][] blocks, boolean[] nonEmpty, int[][] biomes, byte[] blockEntities) {}

    /** Native buffers of one thread, for up to {@code sections} sections. */
    private static final class Buffers {
        final Arena arena = Arena.ofAuto();
        int sections;
        MemorySegment records;
        MemorySegment palettes;
        MemorySegment indices;
        MemorySegment biomes;
        MemorySegment data = arena.allocate(Abi.ChunkData.SIZE, 8);
        final short[] index = new short[VOLUME];
        final int[] palette = new int[VOLUME];

        void ensure(int count) {
            if (count <= sections) {
                return;
            }
            sections = count;
            records = arena.allocate(Abi.ChunkSection.SIZE * count, 8);
            palettes = arena.allocate(4L * VOLUME * count, 8);
            indices = arena.allocate(2L * VOLUME * count, 8);
            biomes = arena.allocate(4L * BIOMES * count, 8);
        }

        MemorySegment record(int i) {
            return records.asSlice(i * Abi.ChunkSection.SIZE, Abi.ChunkSection.SIZE);
        }
    }

    private static final ThreadLocal<Buffers> BUFFERS = ThreadLocal.withInitial(Buffers::new);

    private static MemorySegment header(Buffers b, int x, int z, int flags, int count) {
        MemorySegment d = b.data;
        d.fill((byte) 0);
        d.set(JAVA_INT, Abi.ChunkData.size, (int) Abi.ChunkData.SIZE);
        d.set(JAVA_INT, Abi.ChunkData.x, x);
        d.set(JAVA_INT, Abi.ChunkData.z, z);
        d.set(JAVA_INT, Abi.ChunkData.flags, flags);
        d.set(ADDRESS, Abi.ChunkData.sections, b.records);
        d.set(JAVA_INT, Abi.ChunkData.section_count, count);
        d.set(JAVA_INT, Abi.ChunkData.section_stride, (int) Abi.ChunkSection.SIZE);
        return d;
    }

    /**
     * Calls a batch function: from FAWE's own threads without a context, from the callback
     * thread (the host refuses a call without context there) with the callback's context.
     */
    private interface Call {
        int run(MemorySegment ctx);
    }

    private static int call(Call call) {
        int status = call.run(MemorySegment.NULL);
        MemorySegment ctx = Ctx.current();
        if (status == Abi.status.WRONG_OWNER && !ctx.equals(MemorySegment.NULL)) {
            status = call.run(ctx);
        }
        return status;
    }

    /**
     * Whether this thread runs a plugin callback (the host refuses a batch call without context
     * there); such a thread may use the callback's context.
     */
    static boolean inCallback() {
        Buffers b = BUFFERS.get();
        b.ensure(1);
        MemorySegment d = header(b, 0, 0, 0, 0);
        return Host.chunk_read(Native.plugin, MemorySegment.NULL, 0, d) == Abi.status.WRONG_OWNER;
    }

    /** Reads every section of a chunk; null when it is not loaded (and {@code load} is false). */
    static Snapshot read(VanilliteFaweAdapter adapter, int world, int x, int z, int minSection, int count, boolean load,
            boolean blockEntities) {
        Buffers b = BUFFERS.get();
        b.ensure(count);
        for (int i = 0; i < count; i++) {
            MemorySegment r = b.record(i);
            r.set(JAVA_INT, Abi.ChunkSection.y, minSection + i);
            r.set(JAVA_INT, Abi.ChunkSection.palette_len, 0);
            r.set(ADDRESS, Abi.ChunkSection.palette, b.palettes.asSlice(4L * VOLUME * i));
            r.set(ADDRESS, Abi.ChunkSection.indices, b.indices.asSlice(2L * VOLUME * i));
            r.set(ADDRESS, Abi.ChunkSection.biomes, b.biomes.asSlice(4L * BIOMES * i));
        }
        var s = Native.scratch();
        MemorySegment d = header(b, x, z, load ? Abi.batch_flag.LOAD : 0, count);
        if (blockEntities) {
            d.set(ADDRESS, Abi.ChunkData.block_entities_out, Native.sink(s));
        }
        int status = call(ctx -> Host.chunk_read(Native.plugin, ctx, world, d));
        if (status == Abi.status.NOT_FOUND) {
            return null;
        }
        if (status != Abi.status.OK) {
            throw new IllegalStateException("chunk_read failed with status " + status);
        }
        char[][] blocks = new char[count][];
        boolean[] nonEmpty = new boolean[count];
        int[][] biomes = new int[count][];
        int[] toOrdinal = adapter.idToOrdinal();
        for (int i = 0; i < count; i++) {
            int len = b.record(i).get(JAVA_INT, Abi.ChunkSection.palette_len);
            MemorySegment.copy(b.palettes, JAVA_INT, 4L * VOLUME * i, b.palette, 0, len);
            char[] ordinals = new char[len];
            for (int p = 0; p < len; p++) {
                int id = b.palette[p];
                ordinals[p] = (char) (id >= 0 && id < toOrdinal.length ? toOrdinal[id] : 0);
                nonEmpty[i] |= ordinals[p] > BlockTypesCache.ReservedIDs.VOID_AIR;
            }
            MemorySegment.copy(b.indices, JAVA_SHORT, 2L * VOLUME * i, b.index, 0, VOLUME);
            char[] out = new char[VOLUME];
            for (int k = 0; k < VOLUME; k++) {
                out[k] = ordinals[b.index[k]];
            }
            blocks[i] = out;
            int[] cells = new int[BIOMES];
            MemorySegment.copy(b.biomes, JAVA_INT, 4L * BIOMES * i, cells, 0, BIOMES);
            biomes[i] = cells;
        }
        return new Snapshot(blocks, nonEmpty, biomes, blockEntities ? Native.sunkBytes() : null);
    }

    /** Per thread: palette slot plus one by FAWE ordinal (0: not in the palette yet). */
    private static final ThreadLocal<int[]> SLOTS = new ThreadLocal<>();

    /**
     * Writes sections ({@code blocks[i]} FAWE ordinals with 0 for "keep", or null; {@code biomes[i]}
     * 64 server biome ids with {@link #NO_BLOCK} for "keep", or null) and block entities (binary NBT).
     * Returns the number of blocks that changed; -1 when the chunk is not loaded.
     */
    static int write(VanilliteFaweAdapter adapter, int world, int x, int z, int[] ys, char[][] blocks, int[][] biomes,
            byte[] blockEntities, boolean update) {
        int count = ys.length;
        Buffers b = BUFFERS.get();
        b.ensure(Math.max(count, 1));
        int[] toId = adapter.ordinalToId();
        int[] slots = SLOTS.get();
        if (slots == null || slots.length < toId.length) {
            slots = new int[toId.length];
            SLOTS.set(slots);
        }
        for (int i = 0; i < count; i++) {
            MemorySegment r = b.record(i);
            r.set(JAVA_INT, Abi.ChunkSection.y, ys[i]);
            char[] section = blocks[i];
            int len = 0;
            if (section != null) {
                for (int k = 0; k < VOLUME; k++) {
                    char ordinal = section[k];
                    int slot = slots[ordinal];
                    if (slot == 0) {
                        int id = ordinal == 0 || ordinal >= toId.length ? NO_BLOCK : toId[ordinal];
                        b.palette[len] = id < 0 ? NO_BLOCK : id;
                        slot = ++len;
                        slots[ordinal] = slot;
                    }
                    b.index[k] = (short) (slot - 1);
                }
                for (int k = 0; k < VOLUME; k++) {
                    slots[section[k]] = 0;
                }
                MemorySegment.copy(b.palette, 0, b.palettes, JAVA_INT, 4L * VOLUME * i, len);
                MemorySegment.copy(b.index, 0, b.indices, JAVA_SHORT, 2L * VOLUME * i, VOLUME);
            }
            r.set(JAVA_INT, Abi.ChunkSection.palette_len, len);
            r.set(ADDRESS, Abi.ChunkSection.palette, b.palettes.asSlice(4L * VOLUME * i));
            r.set(ADDRESS, Abi.ChunkSection.indices, section == null ? MemorySegment.NULL : b.indices.asSlice(2L * VOLUME * i));
            int[] cells = biomes == null ? null : biomes[i];
            if (cells != null) {
                MemorySegment.copy(cells, 0, b.biomes, JAVA_INT, 4L * BIOMES * i, BIOMES);
            }
            r.set(ADDRESS, Abi.ChunkSection.biomes, cells == null ? MemorySegment.NULL : b.biomes.asSlice(4L * BIOMES * i));
        }
        var s = Native.scratch();
        MemorySegment d = header(b, x, z, Abi.batch_flag.LOAD | (update ? Abi.batch_flag.UPDATE : 0), count);
        if (blockEntities != null && blockEntities.length > 0) {
            MemorySegment bytes = s.alloc(blockEntities.length);
            MemorySegment.copy(blockEntities, 0, bytes, JAVA_BYTE, 0, blockEntities.length);
            d.set(ADDRESS, Abi.ChunkData.block_entities_in + Abi.Bytes.ptr, bytes);
            d.set(JAVA_LONG, Abi.ChunkData.block_entities_in + Abi.Bytes.len, blockEntities.length);
        }
        int status = call(ctx -> Host.chunk_write(Native.plugin, ctx, world, d));
        if (status == Abi.status.NOT_FOUND) {
            return -1;
        }
        if (status != Abi.status.OK) {
            throw new IllegalStateException("chunk_write failed with status " + status);
        }
        return d.get(JAVA_INT, Abi.ChunkData.changed);
    }
}
