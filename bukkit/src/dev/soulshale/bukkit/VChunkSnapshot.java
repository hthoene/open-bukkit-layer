// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.Abi;
import dev.soulshale.jvm.abi.Host;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/**
 * A chunk's blocks and biomes as they were when it was taken ({@code Chunk.getChunkSnapshot}):
 * every section read at once from the server ({@code chunk_read}), then readable from any thread.
 * Light is not part of it.
 */
public abstract class VChunkSnapshot implements ChunkSnapshot {
    private static final java.lang.invoke.MethodHandle NEW = Impl.constructor(VChunkSnapshot.class, Taken.class);

    /** What was read of the chunk. */
    record Taken(VWorld world, int x, int z, int minSection, int[][] palettes, short[][] indices, int[][] biomes, long fullTime) {}

    private final String worldName;
    private final NamespacedKey worldKey;
    private final int x;
    private final int z;
    private final int minSection;
    private final long fullTime;
    /** Per section: the block state ids of its palette. */
    private final int[][] palettes;
    /** Per section: the palette index of each block, null for a section of one state. */
    private final short[][] indices;
    /** Per section: 64 numeric biome ids. */
    private final int[][] biomes;
    private final BlockData[][] data;

    protected VChunkSnapshot(Taken t) {
        this.worldName = t.world.getName();
        this.worldKey = t.world.getKey();
        this.x = t.x;
        this.z = t.z;
        this.minSection = t.minSection;
        this.palettes = t.palettes;
        this.indices = t.indices;
        this.biomes = t.biomes;
        this.fullTime = t.fullTime;
        this.data = new BlockData[t.palettes.length][];
    }

    /** The biome ids of the server (the line numbers of its biome registry). */
    private static volatile GenBiomes ids;

    static GenBiomes biomeIds() {
        GenBiomes b = ids;
        if (b == null) {
            var s = Native.scratch();
            String[] keys = Host.registry_entries(Native.plugin, s.str("minecraft:worldgen/biome"), Native.sink(s)) == Abi.status.OK
                    ? Native.sunk().split("\n") : new String[0];
            ids = b = new GenBiomes(keys);
        }
        return b;
    }

    /** Takes a chunk with its blocks and biomes, loading it when needed. */
    static ChunkSnapshot take(VWorld world, int x, int z) {
        int minSection = world.getMinHeight() >> 4;
        int count = (world.getMaxHeight() - world.getMinHeight()) >> 4;
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment sections = arena.allocate(Abi.ChunkSection.SIZE * count, 8);
            MemorySegment[] palette = new MemorySegment[count];
            MemorySegment[] index = new MemorySegment[count];
            MemorySegment[] biome = new MemorySegment[count];
            for (int i = 0; i < count; i++) {
                MemorySegment sec = sections.asSlice(Abi.ChunkSection.SIZE * i, Abi.ChunkSection.SIZE);
                palette[i] = arena.allocate(4L * 4096, 4);
                index[i] = arena.allocate(2L * 4096, 2);
                biome[i] = arena.allocate(4L * 64, 4);
                sec.set(JAVA_INT, Abi.ChunkSection.y, minSection + i);
                sec.set(ADDRESS, Abi.ChunkSection.palette, palette[i]);
                sec.set(ADDRESS, Abi.ChunkSection.indices, index[i]);
                sec.set(ADDRESS, Abi.ChunkSection.biomes, biome[i]);
            }
            MemorySegment req = arena.allocate(Abi.ChunkData.SIZE, 8);
            req.set(JAVA_INT, Abi.ChunkData.size, (int) Abi.ChunkData.SIZE);
            req.set(JAVA_INT, Abi.ChunkData.x, x);
            req.set(JAVA_INT, Abi.ChunkData.z, z);
            req.set(JAVA_INT, Abi.ChunkData.flags, Abi.batch_flag.LOAD);
            req.set(ADDRESS, Abi.ChunkData.sections, sections);
            req.set(JAVA_INT, Abi.ChunkData.section_count, count);
            req.set(JAVA_INT, Abi.ChunkData.section_stride, (int) Abi.ChunkSection.SIZE);
            Ctx.check(Host.chunk_read(Native.plugin, Ctx.current(), world.id, req), "Chunk.getChunkSnapshot");
            int[][] palettes = new int[count][];
            short[][] indices = new short[count][];
            int[][] biomes = new int[count][];
            for (int i = 0; i < count; i++) {
                int len = sections.get(JAVA_INT, Abi.ChunkSection.SIZE * i + Abi.ChunkSection.palette_len);
                palettes[i] = palette[i].asSlice(0, 4L * len).toArray(JAVA_INT);
                indices[i] = len == 1 ? null : index[i].toArray(JAVA_SHORT);
                biomes[i] = biome[i].toArray(JAVA_INT);
            }
            Taken t = new Taken(world, x, z, minSection, palettes, indices, biomes, world.getFullTime());
            try {
                return (VChunkSnapshot) NEW.invokeExact(t);
            } catch (Throwable e) {
                throw Native.rethrow(e);
            }
        }
    }

    private int section(int y) {
        int s = (y >> 4) - minSection;
        if (s < 0 || s >= palettes.length) {
            throw new IllegalArgumentException("Y " + y + " is outside the world's height");
        }
        return s;
    }

    private static void checkXz(int bx, int bz) {
        if (bx < 0 || bx > 15 || bz < 0 || bz > 15) {
            throw new IllegalArgumentException("Block coordinates must be within 0 and 15 (" + bx + ", " + bz + ")");
        }
    }

    /** The palette index of a block. */
    private int paletteIndex(int s, int bx, int y, int bz) {
        short[] idx = indices[s];
        return idx == null ? 0 : idx[((y & 15) * 16 + bz) * 16 + bx] & 0xffff;
    }

    private int state(int bx, int y, int bz) {
        checkXz(bx, bz);
        int s = section(y);
        return palettes[s][paletteIndex(s, bx, y, bz)];
    }

    @Override
    public int getX() {
        return x;
    }

    @Override
    public int getZ() {
        return z;
    }

    @Override
    public String getWorldName() {
        return worldName;
    }

    @Override
    public NamespacedKey getWorldKey() {
        return worldKey;
    }

    @Override
    public long getCaptureFullTime() {
        return fullTime;
    }

    @Override
    public BlockData getBlockData(int bx, int y, int bz) {
        checkXz(bx, bz);
        int s = section(y);
        int p = paletteIndex(s, bx, y, bz);
        BlockData[] cache = data[s];
        if (cache == null) {
            data[s] = cache = new BlockData[palettes[s].length];
        }
        BlockData d = cache[p];
        if (d == null) {
            cache[p] = d = VBlockData.of(palettes[s][p]);
        }
        return d.clone();
    }

    @Override
    public Material getBlockType(int bx, int y, int bz) {
        return getBlockData(bx, y, bz).getMaterial();
    }

    @Override
    public boolean isSectionEmpty(int sy) {
        int s = sy - minSection;
        if (s < 0 || s >= palettes.length) {
            throw new IllegalArgumentException("Section " + sy + " is outside the world's height");
        }
        for (int state : palettes[s]) {
            if (!VBlockData.of(state).getMaterial().isAir()) {
                return false;
            }
        }
        return true;
    }

    /** The highest block that is not air, as the {@code WORLD_SURFACE} heightmap (one below the world without any). */
    @Override
    public int getHighestBlockYAt(int bx, int bz) {
        checkXz(bx, bz);
        for (int s = palettes.length - 1; s >= 0; s--) {
            boolean anyBlock = false;
            for (int state : palettes[s]) {
                anyBlock |= !VBlockData.of(state).getMaterial().isAir();
            }
            if (!anyBlock) {
                continue;
            }
            int base = (s + minSection) << 4;
            for (int y = base + 15; y >= base; y--) {
                if (!VBlockData.of(palettes[s][paletteIndex(s, bx, y, bz)]).getMaterial().isAir()) {
                    return y;
                }
            }
        }
        return (minSection << 4) - 1;
    }

    @Override
    public Biome getBiome(int bx, int y, int bz) {
        checkXz(bx, bz);
        int s = section(y);
        return biomeIds().biome(biomes[s][(((y & 15) >> 2) * 4 + (bz >> 2)) * 4 + (bx >> 2)]);
    }

    @Override
    @SuppressWarnings("deprecation")
    public Biome getBiome(int bx, int bz) {
        return getBiome(bx, minSection << 4, bz);
    }

    @Override
    public boolean contains(BlockData block) {
        VEntityKinds.notNull(block, "Block");
        for (int[] palette : palettes) {
            for (int state : palette) {
                if (VBlockData.of(state).equals(block)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean contains(Biome biome) {
        VEntityKinds.notNull(biome, "Biome");
        int id = biomeIds().id(biome);
        for (int[] section : biomes) {
            for (int b : section) {
                if (b == id) {
                    return true;
                }
            }
        }
        return false;
    }
}
