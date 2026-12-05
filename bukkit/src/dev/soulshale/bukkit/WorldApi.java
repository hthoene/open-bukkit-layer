// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/** Helpers around the plugin ABI 2 calls of worlds, blocks and chunks. */
final class WorldApi {
    private WorldApi() {}

    /** What the server tells about a world ({@code SsWorlds.WorldInfo}). */
    record Info(int environment, int flags, long seed, String dimension, String folder, int minY, int height,
            String dimensionType) {}

    /** A world's info; null when the server does not know the world. */
    static Info info(int world) {
        Native.scratch();
        Info[] found = {null};
        int status = Native.forEach(sink -> SsWorlds.info(Native.plugin, Api.world(world), sink), item -> found[0] = new Info(
                item.get(JAVA_INT, SsWorlds.WorldInfo.environment),
                item.get(JAVA_INT, SsWorlds.WorldInfo.flags),
                item.get(JAVA_LONG, SsWorlds.WorldInfo.seed),
                Native.string(item.asSlice(SsWorlds.WorldInfo.dimension, SsCore.Str.SIZE)),
                Native.string(item.asSlice(SsWorlds.WorldInfo.folder, SsCore.Str.SIZE)),
                item.get(JAVA_INT, SsWorlds.WorldInfo.min_y),
                item.get(JAVA_INT, SsWorlds.WorldInfo.height),
                dimensionType(item)));
        return status == SsCore.status.OK ? found[0] : null;
    }

    /** The dimension type of a {@code WorldInfo} (since worlds 2.7); its environment's from older servers. */
    private static String dimensionType(MemorySegment item) {
        if (item.get(JAVA_INT, SsWorlds.WorldInfo.size) >= SsWorlds.WorldInfo.dimension_type + SsCore.Str.SIZE) {
            String type = Native.string(item.asSlice(SsWorlds.WorldInfo.dimension_type, SsCore.Str.SIZE));
            if (type != null && !type.isEmpty()) {
                return type;
            }
        }
        return switch (item.get(JAVA_INT, SsWorlds.WorldInfo.environment)) {
            case SsWorlds.environment.NETHER -> "minecraft:the_nether";
            case SsWorlds.environment.THE_END -> "minecraft:the_end";
            default -> "minecraft:overworld";
        };
    }

    /** An {@code Aabb} record in the thread's scratch. */
    static MemorySegment aabb(double x0, double y0, double z0, double x1, double y1, double z1) {
        MemorySegment rec = Native.scratchKept().alloc(SsCore.Aabb.SIZE);
        rec.set(JAVA_DOUBLE, SsCore.Aabb.min + SsCore.Vec3.x, x0);
        rec.set(JAVA_DOUBLE, SsCore.Aabb.min + SsCore.Vec3.y, y0);
        rec.set(JAVA_DOUBLE, SsCore.Aabb.min + SsCore.Vec3.z, z0);
        rec.set(JAVA_DOUBLE, SsCore.Aabb.max + SsCore.Vec3.x, x1);
        rec.set(JAVA_DOUBLE, SsCore.Aabb.max + SsCore.Vec3.y, y1);
        rec.set(JAVA_DOUBLE, SsCore.Aabb.max + SsCore.Vec3.z, z1);
        return rec;
    }

    /** A {@code BlockBox} record (both corners inclusive) in the thread's scratch. */
    static MemorySegment box(int x0, int y0, int z0, int x1, int y1, int z1) {
        MemorySegment rec = Native.scratchKept().alloc(SsCore.BlockBox.SIZE);
        rec.set(JAVA_INT, SsCore.BlockBox.min + SsCore.BlockPos.x, x0);
        rec.set(JAVA_INT, SsCore.BlockBox.min + SsCore.BlockPos.y, y0);
        rec.set(JAVA_INT, SsCore.BlockBox.min + SsCore.BlockPos.z, z0);
        rec.set(JAVA_INT, SsCore.BlockBox.max + SsCore.BlockPos.x, x1);
        rec.set(JAVA_INT, SsCore.BlockBox.max + SsCore.BlockPos.y, y1);
        rec.set(JAVA_INT, SsCore.BlockBox.max + SsCore.BlockPos.z, z1);
        return rec;
    }

    /** A {@code Location} record of a Bukkit location in this world, in the thread's scratch. */
    static MemorySegment location(int world, org.bukkit.Location l) {
        return Native.scratchKept().location(Api.handle(world), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    // ----- Chunk batches

    /** Sets an {@code Items} field: {@code len} elements at {@code data}; empty for a null segment. */
    static void items(MemorySegment rec, long offset, MemorySegment data, long len) {
        boolean none = data == null || data.equals(MemorySegment.NULL);
        rec.set(ADDRESS, offset + SsCore.Items.ptr, none ? MemorySegment.NULL : data);
        rec.set(JAVA_LONG, offset + SsCore.Items.len, none ? 0 : len);
    }

    /**
     * Fills a {@code ChunkSection} record: room for 4096 palette entries and 4096 indices, and
     * 64 biomes; a null segment leaves that part out.
     */
    static void section(MemorySegment sec, int y, MemorySegment palette, MemorySegment indices, MemorySegment biomes) {
        sec.set(JAVA_INT, SsChunks.ChunkSection.size, (int) SsChunks.ChunkSection.SIZE);
        sec.set(JAVA_INT, SsChunks.ChunkSection.y, y);
        items(sec, SsChunks.ChunkSection.palette, palette, 4096);
        sec.set(JAVA_INT, SsChunks.ChunkSection.palette_len, 0);
        items(sec, SsChunks.ChunkSection.indices, indices, 4096);
        items(sec, SsChunks.ChunkSection.biomes, biomes, 64);
    }

    /** Fills a {@code ChunkData} record for a chunk, without sections and block entities. */
    static void chunkData(MemorySegment req, int x, int z, int flags) {
        req.fill((byte) 0);
        req.set(JAVA_INT, SsChunks.ChunkData.size, (int) SsChunks.ChunkData.SIZE);
        req.set(JAVA_INT, SsChunks.ChunkData.x, x);
        req.set(JAVA_INT, SsChunks.ChunkData.z, z);
        req.set(JAVA_INT, SsChunks.ChunkData.flags, flags);
    }

    /**
     * Reads sections of a chunk: at once in a callback that owns the world, queued to the
     * world's owner from a thread that runs no callback.
     */
    static int read(int world, MemorySegment data) {
        MemorySegment ctx = Ctx.current();
        MemorySegment handle = Api.world(world);
        return ctx.equals(MemorySegment.NULL)
                ? SsChunks.read_queued(Native.plugin, handle, data)
                : SsChunks.read(ctx, handle, data);
    }

    /** Writes sections of a chunk, from the same threads as {@link #read}. */
    static int write(int world, MemorySegment data) {
        MemorySegment ctx = Ctx.current();
        MemorySegment handle = Api.world(world);
        return ctx.equals(MemorySegment.NULL)
                ? SsChunks.write_queued(Native.plugin, handle, data)
                : SsChunks.write(ctx, handle, data);
    }
}
