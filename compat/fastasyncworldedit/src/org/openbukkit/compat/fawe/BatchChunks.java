// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.fawe;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

import com.sk89q.worldedit.world.block.BlockTypesCache;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import org.openbukkit.Api;
import org.openbukkit.Ctx;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * Whole chunk sections through the server's batch block functions ({@code soulshale.chunks}
 * {@code read} and {@code write}): FAWE's threads call their queued forms, the server runs them
 * on the world's owner between its ticks; a callback that owns the world runs them at once.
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
        MemorySegment data = arena.allocate(SoulChunks.ChunkData.SIZE, 8);
        final short[] index = new short[VOLUME];
        final int[] palette = new int[VOLUME];

        void ensure(int count) {
            if (count <= sections) {
                return;
            }
            sections = count;
            records = arena.allocate(SoulChunks.ChunkSection.SIZE * count, 8);
            palettes = arena.allocate(4L * VOLUME * count, 8);
            indices = arena.allocate(2L * VOLUME * count, 8);
            biomes = arena.allocate(4L * BIOMES * count, 8);
        }

        MemorySegment record(int i) {
            return records.asSlice(i * SoulChunks.ChunkSection.SIZE, SoulChunks.ChunkSection.SIZE);
        }
    }

    private static final ThreadLocal<Buffers> BUFFERS = ThreadLocal.withInitial(Buffers::new);

    private static MemorySegment header(Buffers b, int x, int z, int flags, int count) {
        MemorySegment d = b.data;
        d.fill((byte) 0);
        d.set(JAVA_INT, SoulChunks.ChunkData.size, (int) SoulChunks.ChunkData.SIZE);
        d.set(JAVA_INT, SoulChunks.ChunkData.x, x);
        d.set(JAVA_INT, SoulChunks.ChunkData.z, z);
        d.set(JAVA_INT, SoulChunks.ChunkData.flags, flags);
        items(d, SoulChunks.ChunkData.sections, b.records, count);
        return d;
    }

    /** Sets an {@code Items} field: {@code len} elements at {@code data}, empty for {@code NULL}. */
    private static void items(MemorySegment rec, long offset, MemorySegment data, long len) {
        boolean none = data.equals(MemorySegment.NULL);
        rec.set(ADDRESS, offset + SoulCore.Items.ptr, data);
        rec.set(JAVA_LONG, offset + SoulCore.Items.len, none ? 0 : len);
    }

    /** Fills the size and the section Y of a section record. */
    private static void section(MemorySegment r, int y) {
        r.set(JAVA_INT, SoulChunks.ChunkSection.size, (int) SoulChunks.ChunkSection.SIZE);
        r.set(JAVA_INT, SoulChunks.ChunkSection.y, y);
    }

    /**
     * Calls a batch function: queued from FAWE's own threads, from the callback thread (the host
     * refuses a queued call there) with the callback's context.
     */
    private static int call(boolean write, int world, MemorySegment d) {
        MemorySegment handle = Api.world(world);
        int status = write
                ? SoulChunks.write_queued(Native.plugin, handle, d)
                : SoulChunks.read_queued(Native.plugin, handle, d);
        MemorySegment ctx = Ctx.current();
        if (status == SoulCore.status.WRONG_OWNER && !ctx.equals(MemorySegment.NULL)) {
            status = write ? SoulChunks.write(ctx, handle, d) : SoulChunks.read(ctx, handle, d);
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
        return SoulChunks.read_queued(Native.plugin, Api.world(0), d) == SoulCore.status.WRONG_OWNER;
    }

    /** Reads every section of a chunk; null when it is not loaded (and {@code load} is false). */
    static Snapshot read(
            OpenBukkitFaweAdapter adapter,
            int world,
            int x,
            int z,
            int minSection,
            int count,
            boolean load,
            boolean blockEntities) {
        Buffers b = BUFFERS.get();
        b.ensure(count);
        for (int i = 0; i < count; i++) {
            MemorySegment r = b.record(i);
            section(r, minSection + i);
            items(r, SoulChunks.ChunkSection.palette, b.palettes.asSlice(4L * VOLUME * i), VOLUME);
            r.set(JAVA_INT, SoulChunks.ChunkSection.palette_len, 0);
            items(r, SoulChunks.ChunkSection.indices, b.indices.asSlice(2L * VOLUME * i), VOLUME);
            items(r, SoulChunks.ChunkSection.biomes, b.biomes.asSlice(4L * BIOMES * i), BIOMES);
        }
        var s = Native.scratch();
        MemorySegment d = header(b, x, z, load ? SoulChunks.batch_flag.LOAD : 0, count);
        if (blockEntities) {
            d.set(ADDRESS, SoulChunks.ChunkData.block_entities_out, Native.sink(s));
        }
        int status = call(false, world, d);
        if (status == SoulCore.status.NOT_LOADED || status == SoulCore.status.NOT_FOUND) {
            return null;
        }
        if (status != SoulCore.status.OK) {
            throw new IllegalStateException("chunks.read failed with status " + status);
        }
        char[][] blocks = new char[count][];
        boolean[] nonEmpty = new boolean[count];
        int[][] biomes = new int[count][];
        int[] toOrdinal = adapter.idToOrdinal();
        for (int i = 0; i < count; i++) {
            int len = b.record(i).get(JAVA_INT, SoulChunks.ChunkSection.palette_len);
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
    static int write(
            OpenBukkitFaweAdapter adapter,
            int world,
            int x,
            int z,
            int[] ys,
            char[][] blocks,
            int[][] biomes,
            byte[] blockEntities,
            boolean update) {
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
            section(r, ys[i]);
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
            items(r, SoulChunks.ChunkSection.palette, b.palettes.asSlice(4L * VOLUME * i), len);
            r.set(JAVA_INT, SoulChunks.ChunkSection.palette_len, len);
            items(
                    r,
                    SoulChunks.ChunkSection.indices,
                    section == null ? MemorySegment.NULL : b.indices.asSlice(2L * VOLUME * i),
                    VOLUME);
            int[] cells = biomes == null ? null : biomes[i];
            if (cells != null) {
                MemorySegment.copy(cells, 0, b.biomes, JAVA_INT, 4L * BIOMES * i, BIOMES);
            }
            items(
                    r,
                    SoulChunks.ChunkSection.biomes,
                    cells == null ? MemorySegment.NULL : b.biomes.asSlice(4L * BIOMES * i),
                    BIOMES);
        }
        var s = Native.scratch();
        MemorySegment d =
                header(b, x, z, SoulChunks.batch_flag.LOAD | (update ? SoulChunks.batch_flag.UPDATE : 0), count);
        if (blockEntities != null && blockEntities.length > 0) {
            MemorySegment bytes = s.alloc(blockEntities.length);
            MemorySegment.copy(blockEntities, 0, bytes, JAVA_BYTE, 0, blockEntities.length);
            d.set(ADDRESS, SoulChunks.ChunkData.block_entities_in + SoulCore.Bytes.ptr, bytes);
            d.set(JAVA_LONG, SoulChunks.ChunkData.block_entities_in + SoulCore.Bytes.len, blockEntities.length);
        }
        int status = call(true, world, d);
        if (status == SoulCore.status.NOT_LOADED || status == SoulCore.status.NOT_FOUND) {
            return -1;
        }
        if (status != SoulCore.status.OK) {
            throw new IllegalStateException("chunks.write failed with status " + status);
        }
        return d.get(JAVA_INT, SoulChunks.ChunkData.changed);
    }
}
