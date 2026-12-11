// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.generator.LimitedRegion;
import org.openbukkit.jvm.Native;

/**
 * The {@link LimitedRegion} a {@code BlockPopulator} gets: the server's arrays of the 3×3 chunks
 * around the populated one after the features step (blocks {@code ((y - minY) * 48 + z) * 48 + x},
 * biome cells {@code ((qy * 12) + qz) * 12 + qx}, from the area's lowest corner), no copy; the
 * server keeps what changed. Coordinates are world coordinates. Entities and block entities are
 * not part of the area: there are none, and spawning or placing them is not supported.
 */
public abstract class VLimitedRegion implements LimitedRegion {
    private static final MethodHandle NEW = Impl.constructor(
            VLimitedRegion.class,
            MemorySegment.class,
            MemorySegment.class,
            int.class,
            int.class,
            int.class,
            int.class,
            GenBiomes.class,
            World.class);
    private static final int W = 48;

    private final MemorySegment blocks;
    private final MemorySegment biomes;
    private final int minY;
    private final int height;
    private final int chunkX;
    private final int chunkZ;
    private final GenBiomes ids;
    private final World world;

    protected VLimitedRegion(
            MemorySegment blocks,
            MemorySegment biomes,
            int minY,
            int height,
            int chunkX,
            int chunkZ,
            GenBiomes ids,
            World world) {
        this.blocks = blocks;
        this.biomes = biomes;
        this.minY = minY;
        this.height = height;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.ids = ids;
        this.world = world;
    }

    static VLimitedRegion of(
            MemorySegment blocks,
            MemorySegment biomes,
            int minY,
            int height,
            int chunkX,
            int chunkZ,
            GenBiomes ids,
            World world) {
        try {
            return (VLimitedRegion) NEW.invokeExact(blocks, biomes, minY, height, chunkX, chunkZ, ids, world);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    private int originX() {
        return (chunkX - 1) * 16;
    }

    private int originZ() {
        return (chunkZ - 1) * 16;
    }

    private long index(int x, int y, int z) {
        int lx = x - originX();
        int lz = z - originZ();
        if (lx < 0 || lx >= W || lz < 0 || lz >= W || y < minY || y >= minY + height) {
            return -1;
        }
        return ((long) (y - minY) * W + lz) * W + lx;
    }

    private long biomeIndex(int x, int y, int z) {
        int lx = x - originX();
        int lz = z - originZ();
        if (lx < 0 || lx >= W || lz < 0 || lz >= W) {
            return -1;
        }
        int qy = (Math.clamp(y, minY, minY + height - 1) - minY) >> 2;
        long i = ((long) qy * 12 + (lz >> 2)) * 12 + (lx >> 2);
        return i < biomes.byteSize() / 4 ? i : -1;
    }

    private int stateAt(int x, int y, int z) {
        long i = index(x, y, z);
        return i < 0 ? Materials.state(Material.AIR) : blocks.getAtIndex(JAVA_INT, i);
    }

    private void set(int x, int y, int z, int state) {
        long i = index(x, y, z);
        if (i < 0) {
            throw new IllegalArgumentException(
                    "Position " + x + " " + y + " " + z + " is outside the region of chunk " + chunkX + " " + chunkZ);
        }
        blocks.setAtIndex(JAVA_INT, i, state);
    }

    @Override
    public int getBuffer() {
        return 16;
    }

    @Override
    public boolean isInRegion(Location location) {
        return isInRegion(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    @Override
    public boolean isInRegion(int x, int y, int z) {
        return index(x, y, z) >= 0;
    }

    @Override
    public int getCenterChunkX() {
        return chunkX;
    }

    @Override
    public int getCenterChunkZ() {
        return chunkZ;
    }

    @Override
    public World getWorld() {
        return world;
    }

    @Override
    public NamespacedKey getKey() {
        return world.getKey();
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
    public void setBlockData(int x, int y, int z, BlockData data) {
        set(
                x,
                y,
                z,
                data instanceof VBlockData v
                        ? v.stateId()
                        : ((VBlockData) VBlockData.parse(data.getAsString())).stateId());
    }

    /** The block there as a state of no world (the chunk is still generating, its block entities are not made yet). */
    @Override
    public BlockState getBlockState(int x, int y, int z) {
        int state = stateAt(x, y, z);
        Material type = Materials.of(state);
        if (type.asBlockType() instanceof org.openbukkit.registry.VBlockType t && t.hasBlockEntity()) {
            java.util.Map<String, Object> nbt = new java.util.LinkedHashMap<>();
            nbt.put("id", VTileKinds.blockEntityId(type, java.util.Map.of()));
            return VTileKinds.of(null, x, y, z, state, nbt);
        }
        return VBlockState.create(null, x, y, z, state);
    }

    @Override
    public BlockState getBlockState(Location location) {
        return getBlockState(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    /**
     * Sets the state's block. Block entity data cannot go along: the generating chunk carries
     * block states only, so a state with such data is refused rather than placed without it.
     */
    @Override
    public void setBlockState(int x, int y, int z, BlockState state) {
        VEntityKinds.notNull(state, "State");
        if (state instanceof VTileState tile) {
            java.util.Map<String, Object> nbt = new java.util.LinkedHashMap<>(tile.nbt());
            nbt.keySet().removeAll(java.util.List.of("id", "x", "y", "z", "components"));
            if (!nbt.isEmpty() || !tile.getPersistentDataContainer().isEmpty()) {
                throw new UnsupportedOperationException(
                        "Open Bukkit Layer: block entity data cannot be set in a generating region");
            }
        }
        setBlockData(x, y, z, state.getBlockData());
    }

    @Override
    public void setType(int x, int y, int z, Material material) {
        if (!material.isBlock()) {
            throw new IllegalArgumentException("Material " + material + " is not a block");
        }
        set(x, y, z, Materials.state(material));
    }

    @Override
    public Biome getBiome(int x, int y, int z) {
        long i = biomeIndex(x, y, z);
        return i < 0 || ids == null ? Biome.PLAINS : ids.biome(biomes.getAtIndex(JAVA_INT, i));
    }

    @Override
    public Biome getComputedBiome(int x, int y, int z) {
        return getBiome(x, y, z);
    }

    @Override
    public void setBiome(int x, int y, int z, Biome biome) {
        long i = biomeIndex(x, y, z);
        int id = i < 0 || ids == null ? -1 : ids.id(biome);
        if (id >= 0) {
            biomes.setAtIndex(JAVA_INT, i, id);
        }
    }

    @Override
    public int getHighestBlockYAt(int x, int z) {
        return getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
    }

    @Override
    public int getHighestBlockYAt(Location location) {
        return getHighestBlockYAt(location.getBlockX(), location.getBlockZ());
    }

    @Override
    public int getHighestBlockYAt(Location location, HeightMap heightMap) {
        return getHighestBlockYAt(location.getBlockX(), location.getBlockZ(), heightMap);
    }

    /** The highest block that is not air, {@code minY - 1} for none or outside. */
    @Override
    public int getHighestBlockYAt(int x, int z, HeightMap heightMap) {
        for (int y = minY + height - 1; y >= minY; y--) {
            long i = index(x, y, z);
            if (i < 0) {
                return minY - 1;
            }
            if (!Materials.of(blocks.getAtIndex(JAVA_INT, i)).isAir()) {
                return y;
            }
        }
        return minY - 1;
    }

    @Override
    public List<BlockState> getTileEntities() {
        return new ArrayList<>();
    }

    @Override
    public void scheduleBlockUpdate(int x, int y, int z) {
        // The chunk is not live yet: its blocks update when they change after it loads.
    }

    @Override
    public void scheduleFluidUpdate(int x, int y, int z) {
        // As above.
    }

    @Override
    public List<Entity> getEntities() {
        return new ArrayList<>();
    }

    @Override
    public List<LivingEntity> getLivingEntities() {
        return new ArrayList<>();
    }

    @Override
    public <T extends Entity> Collection<T> getEntitiesByClass(Class<T> type) {
        return new ArrayList<>();
    }

    @Override
    public Collection<Entity> getEntitiesByClasses(Class<?>... types) {
        return new ArrayList<>();
    }
}
