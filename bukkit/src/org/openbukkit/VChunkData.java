// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.ChunkGenerator;
import org.openbukkit.jvm.Native;

/**
 * The blocks of a chunk a Bukkit generator fills: the server's dense array of block state ids
 * itself (index {@code ((y - minY) * 16 + z) * 16 + x}), no copy. Positions outside the chunk
 * are ignored on writes and read as air. Biomes are the server's array of the chunk's biome ids
 * (4×4×4 cells, index {@code ((qy * 4) + qz) * 4 + qx}): the generator's biome provider or
 * Vanilla's biomes, which {@code BiomeGrid.setBiome} changes.
 */
public abstract class VChunkData implements ChunkGenerator.ChunkData, ChunkGenerator.BiomeGrid {
    private static final MethodHandle NEW = Impl.constructor(
            VChunkData.class,
            MemorySegment.class,
            int.class,
            int.class,
            int.class,
            int.class,
            MemorySegment.class,
            GenBiomes.class);
    /** The chunk data the calling thread generates ({@code Server.createChunkData}). */
    static final ThreadLocal<VChunkData> CURRENT = new ThreadLocal<>();

    private final MemorySegment blocks;
    private final int minY;
    private final int height;
    private final int chunkX;
    private final int chunkZ;
    private final MemorySegment biomes;
    private final GenBiomes ids;

    protected VChunkData(
            MemorySegment blocks, int minY, int height, int chunkX, int chunkZ, MemorySegment biomes, GenBiomes ids) {
        this.blocks = blocks;
        this.minY = minY;
        this.height = height;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.biomes = biomes;
        this.ids = ids;
    }

    static VChunkData of(
            MemorySegment blocks, int minY, int height, int chunkX, int chunkZ, MemorySegment biomes, GenBiomes ids) {
        try {
            return (VChunkData) NEW.invokeExact(blocks, minY, height, chunkX, chunkZ, biomes, ids);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /** Chunk data outside a generation (air), on the heap. */
    static VChunkData detached(int minY, int height) {
        int[] air = new int[16 * 16 * height];
        java.util.Arrays.fill(air, Materials.state(Material.AIR));
        return of(MemorySegment.ofArray(air), minY, height, 0, 0, MemorySegment.NULL, null);
    }

    private int index(int x, int y, int z) {
        if (x < 0 || x > 15 || z < 0 || z > 15 || y < minY || y >= minY + height) {
            return -1;
        }
        return ((y - minY) * 16 + z) * 16 + x;
    }

    private int stateAt(int x, int y, int z) {
        int i = index(x, y, z);
        return i < 0 ? Materials.state(Material.AIR) : blocks.getAtIndex(JAVA_INT, i);
    }

    private static int state(Material material) {
        if (!material.isBlock()) {
            throw new IllegalArgumentException("Material " + material + " is not a block");
        }
        return Materials.state(material);
    }

    private static int state(BlockData data) {
        return data instanceof VBlockData v
                ? v.stateId()
                : ((VBlockData) VBlockData.parse(data.getAsString())).stateId();
    }

    private void set(int x, int y, int z, int state) {
        int i = index(x, y, z);
        if (i >= 0) {
            blocks.setAtIndex(JAVA_INT, i, state);
        }
    }

    /** Fills the box from the minimum (inclusive) to the maximum (exclusive), clamped to the chunk. */
    private void region(int x0, int y0, int z0, int x1, int y1, int z1, int state) {
        x0 = Math.max(x0, 0);
        z0 = Math.max(z0, 0);
        y0 = Math.max(y0, minY);
        x1 = Math.min(x1, 16);
        z1 = Math.min(z1, 16);
        y1 = Math.min(y1, minY + height);
        for (int y = y0; y < y1; y++) {
            for (int z = z0; z < z1; z++) {
                int row = ((y - minY) * 16 + z) * 16;
                for (int x = x0; x < x1; x++) {
                    blocks.setAtIndex(JAVA_INT, row + x, state);
                }
            }
        }
    }

    /** Takes the blocks of other chunk data (a generator that returned its own). */
    void copyFrom(ChunkGenerator.ChunkData other) {
        if (other instanceof VChunkData v && v.minY == minY && v.height == height) {
            MemorySegment.copy(v.blocks, 0, blocks, 0, blocks.byteSize());
            return;
        }
        int lo = Math.max(minY, other.getMinHeight());
        int hi = Math.min(minY + height, other.getMaxHeight());
        for (int y = lo; y < hi; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    set(x, y, z, state(other.getBlockData(x, y, z)));
                }
            }
        }
    }

    @Override
    public int getMinHeight() {
        return minY;
    }

    @Override
    public int getMaxHeight() {
        return minY + height;
    }

    /** The index of the biome cell of a position, -1 outside the chunk or without biomes. */
    private long biomeIndex(int x, int y, int z) {
        if (ids == null || x < 0 || x > 15 || z < 0 || z > 15 || y < minY || y >= minY + height) {
            return -1;
        }
        long i = ((long) ((y - minY) >> 2) * 4 + (z >> 2)) * 4 + (x >> 2);
        return i < biomes.byteSize() / 4 ? i : -1;
    }

    @Override
    public Biome getBiome(int x, int y, int z) {
        long i = biomeIndex(x, Math.clamp(y, minY, minY + height - 1), z);
        return i < 0 ? Biome.PLAINS : ids.biome(biomes.getAtIndex(JAVA_INT, i));
    }

    @Override
    public Biome getBiome(int x, int z) {
        return getBiome(x, 64, z);
    }

    @Override
    public void setBiome(int x, int z, Biome biome) {
        int id = ids == null ? -1 : ids.id(biome);
        if (id < 0 || x < 0 || x > 15 || z < 0 || z > 15) {
            return;
        }
        for (int y = minY; y < minY + height; y += 4) {
            biomes.setAtIndex(JAVA_INT, biomeIndex(x, y, z), id);
        }
    }

    @Override
    public void setBiome(int x, int y, int z, Biome biome) {
        long i = biomeIndex(x, y, z);
        int id = i < 0 ? -1 : ids.id(biome);
        if (id >= 0) {
            biomes.setAtIndex(JAVA_INT, i, id);
        }
    }

    @Override
    public void setBlock(int x, int y, int z, Material material) {
        set(x, y, z, state(material));
    }

    @Override
    public void setBlock(int x, int y, int z, BlockData data) {
        set(x, y, z, state(data));
    }

    @Override
    public void setRegion(int xMin, int yMin, int zMin, int xMax, int yMax, int zMax, Material material) {
        region(xMin, yMin, zMin, xMax, yMax, zMax, state(material));
    }

    @Override
    public void setRegion(int xMin, int yMin, int zMin, int xMax, int yMax, int zMax, BlockData data) {
        region(xMin, yMin, zMin, xMax, yMax, zMax, state(data));
    }

    @Override
    public Material getType(int x, int y, int z) {
        return Materials.of(stateAt(x, y, z));
    }

    @Override
    public BlockData getBlockData(int x, int y, int z) {
        return VBlockData.of(stateAt(x, y, z));
    }

    @Override
    @SuppressWarnings("deprecation")
    public byte getData(int x, int y, int z) {
        return getTypeAndData(x, y, z).getData();
    }

    @Override
    @SuppressWarnings("deprecation")
    public org.bukkit.material.MaterialData getTypeAndData(int x, int y, int z) {
        return LegacyMaterials.data(getBlockData(x, y, z));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setBlock(int x, int y, int z, org.bukkit.material.MaterialData data) {
        setBlock(x, y, z, legacy(data));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setRegion(
            int xMin, int yMin, int zMin, int xMax, int yMax, int zMax, org.bukkit.material.MaterialData data) {
        setRegion(xMin, yMin, zMin, xMax, yMax, zMax, legacy(data));
    }

    @SuppressWarnings("deprecation")
    private static BlockData legacy(org.bukkit.material.MaterialData data) {
        BlockData b = LegacyMaterials.blockData(data.getItemType(), data.getData());
        if (b == null) {
            throw new IllegalArgumentException("Material " + data.getItemType() + " is not a block");
        }
        return b;
    }

    /** The highest block that is not air (Vanilla's heightmaps less one), {@code minY - 1} for none. */
    @Override
    public int getHeight(HeightMap heightMap, int x, int z) {
        if (x < 0 || x > 15 || z < 0 || z > 15) {
            return minY - 1;
        }
        for (int y = minY + height - 1; y >= minY; y--) {
            if (!Materials.of(blocks.getAtIndex(JAVA_INT, ((y - minY) * 16 + z) * 16 + x))
                    .isAir()) {
                return y;
            }
        }
        return minY - 1;
    }
}
