// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.fawe;

import com.fastasyncworldedit.core.extent.processor.heightmap.HeightMapType;
import com.fastasyncworldedit.core.nbt.FaweCompoundTag;
import com.fastasyncworldedit.core.queue.IChunk;
import com.fastasyncworldedit.core.queue.IChunkGet;
import com.fastasyncworldedit.core.queue.IChunkSet;
import com.fastasyncworldedit.core.queue.IQueueExtent;
import com.fastasyncworldedit.core.queue.implementation.blocks.CharGetBlocks;
import com.sk89q.worldedit.bukkit.BukkitEntity;
import com.sk89q.worldedit.entity.Entity;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.SideEffect;
import com.sk89q.worldedit.world.biome.BiomeType;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockTypesCache;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.World;
import org.enginehub.linbus.stream.LinBinaryIO;
import org.enginehub.linbus.tree.LinCompoundTag;
import org.enginehub.linbus.tree.LinIntTag;
import org.enginehub.linbus.tree.LinListTag;
import org.enginehub.linbus.tree.LinRootEntry;
import org.enginehub.linbus.tree.LinTagType;

/**
 * FAWE's view of one Soulshale chunk. The first read fetches the whole chunk in one batch call
 * (blocks as FAWE ordinals, biomes, block entities); {@link #call} writes FAWE's changes back as
 * whole sections in one batch call. The server recomputes light and heightmaps itself.
 */
final class OpenBukkitGetBlocks extends CharGetBlocks {
    private static final AtomicInteger COPY_KEYS = new AtomicInteger();
    private static final String BLOCK_ENTITIES = "block_entities";

    private final OpenBukkitFaweAdapter adapter;
    private final World world;
    private final int worldId;
    private final int chunkX;
    private final int chunkZ;
    private final int minY;
    private final int maxY;
    private volatile BatchChunks.Snapshot snapshot;
    private Map<BlockVector3, FaweCompoundTag> tiles;
    private Map<UUID, FaweCompoundTag> savedEntities;
    private boolean createCopy;
    private int copyKey = -1;
    private final Map<Integer, IChunkGet> copies = new ConcurrentHashMap<>();

    OpenBukkitGetBlocks(OpenBukkitFaweAdapter adapter, World world, int worldId, int chunkX, int chunkZ) {
        this(adapter, world, worldId, chunkX, chunkZ, null);
    }

    private OpenBukkitGetBlocks(
            OpenBukkitFaweAdapter adapter,
            World world,
            int worldId,
            int chunkX,
            int chunkZ,
            BatchChunks.Snapshot snapshot) {
        super(world.getMinHeight() >> 4, (world.getMaxHeight() - 1) >> 4);
        init(chunkX, chunkZ);
        this.adapter = adapter;
        this.world = world;
        this.worldId = worldId;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minY = world.getMinHeight();
        this.maxY = world.getMaxHeight() - 1;
        this.snapshot = snapshot;
    }

    /** The chunk as read, loading it on first use. */
    private BatchChunks.Snapshot snapshot() {
        BatchChunks.Snapshot s = snapshot;
        if (s == null) {
            synchronized (this) {
                s = snapshot;
                if (s == null) {
                    s = BatchChunks.read(
                            adapter, worldId, chunkX, chunkZ, getMinSectionPosition(), getSectionCount(), true, true);
                    if (s == null) {
                        throw new IllegalStateException("Chunk " + chunkX + "," + chunkZ + " could not be loaded");
                    }
                    snapshot = s;
                }
            }
        }
        return s;
    }

    @Override
    public char[] update(int index, char[] data, boolean aggressive) {
        char[] blocks = snapshot().blocks()[index];
        if (data == null) {
            return blocks.clone();
        }
        System.arraycopy(blocks, 0, data, 0, blocks.length);
        return data;
    }

    @Override
    public boolean hasSection(int layer) {
        int index = layer - getMinSectionPosition();
        boolean[] nonEmpty = snapshot().nonEmpty();
        return index >= 0 && index < nonEmpty.length && nonEmpty[index];
    }

    // ----- Biomes, light, heightmaps

    @Override
    public BiomeType getBiomeType(int x, int y, int z) {
        int section = (y >> 4) - getMinSectionPosition();
        int[][] biomes = snapshot().biomes();
        if (section < 0 || section >= biomes.length) {
            return null;
        }
        int cell = (((y & 15) >> 2) << 4) | (((z & 15) >> 2) << 2) | ((x & 15) >> 2);
        return adapter.faweBiome(biomes[section][cell]);
    }

    @Override
    public int getSkyLight(int x, int y, int z) {
        return 15;
    }

    @Override
    public int getEmittedLight(int x, int y, int z) {
        return 0;
    }

    @Override
    public int[] getHeightMap(HeightMapType type) {
        int[] out = new int[256];
        char[][] blocks = snapshot().blocks();
        for (int column = 0; column < 256; column++) {
            search:
            for (int section = blocks.length - 1; section >= 0; section--) {
                char[] data = blocks[section];
                for (int y = 15; y >= 0; y--) {
                    BlockState state = BlockTypesCache.states[data[(y << 8) | column]];
                    if (type.includes(state)) {
                        out[column] = ((getMinSectionPosition() + section) << 4) + y + 1 - minY;
                        break search;
                    }
                }
            }
        }
        return out;
    }

    @Override
    public void setLightingToGet(char[][] lighting, int startSectionIndex, int endSectionIndex) {
        // The server keeps light itself.
    }

    @Override
    public void setSkyLightingToGet(char[][] lighting, int startSectionIndex, int endSectionIndex) {
        // The server keeps light itself.
    }

    @Override
    public void setHeightmapToGet(HeightMapType type, int[] data) {
        // The server keeps heightmaps itself.
    }

    @Override
    public void removeSectionLighting(int layer, boolean sky) {
        // The server keeps light itself.
    }

    @Override
    public int getMaxY() {
        return maxY;
    }

    @Override
    public int getMinY() {
        return minY;
    }

    // ----- Block entities and entities

    @Override
    public synchronized Map<BlockVector3, FaweCompoundTag> tiles() {
        if (tiles == null) {
            Map<BlockVector3, FaweCompoundTag> out = new HashMap<>();
            byte[] nbt = snapshot().blockEntities();
            if (nbt != null && nbt.length > 0) {
                LinCompoundTag root;
                try {
                    root = LinBinaryIO.readUsing(
                                    new DataInputStream(new ByteArrayInputStream(nbt)), LinRootEntry::readFrom)
                            .value();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                LinListTag<LinCompoundTag> list = root.findListTag(BLOCK_ENTITIES, LinTagType.compoundTag());
                for (LinCompoundTag tag : list == null ? List.<LinCompoundTag>of() : list.value()) {
                    out.put(
                            BlockVector3.at(
                                    tag.getTag("x", LinTagType.intTag()).valueAsInt(),
                                    tag.getTag("y", LinTagType.intTag()).valueAsInt(),
                                    tag.getTag("z", LinTagType.intTag()).valueAsInt()),
                            FaweCompoundTag.of(tag));
                }
            }
            tiles = out;
        }
        return tiles;
    }

    @Override
    public FaweCompoundTag tile(int x, int y, int z) {
        return tiles().get(BlockVector3.at((chunkX << 4) + (x & 15), y, (chunkZ << 4) + (z & 15)));
    }

    @Override
    public Collection<FaweCompoundTag> entities() {
        return entityData().values();
    }

    @Override
    public FaweCompoundTag entity(UUID uuid) {
        return entityData().get(uuid);
    }

    private Map<UUID, FaweCompoundTag> entityData() {
        return savedEntities != null ? savedEntities : adapter.chunkEntities(world, chunkX, chunkZ);
    }

    // BukkitEntity holds only a weak reference. Our wrappers are created per query and must
    // survive until the edit has read their location and state.
    private static final class EditEntity extends BukkitEntity {
        @SuppressWarnings("unused")
        private final org.bukkit.entity.Entity handle;

        EditEntity(org.bukkit.entity.Entity handle) {
            super(handle);
            this.handle = handle;
        }
    }

    @Override
    public Set<Entity> getFullEntities() {
        if (savedEntities != null) {
            throw new UnsupportedOperationException("History contains entity data only");
        }
        Set<Entity> out = new HashSet<>();
        for (org.bukkit.entity.Entity e : adapter.bukkitEntities(world, chunkX, chunkZ)) {
            out.add(new EditEntity(e));
        }
        return out;
    }

    // ----- Copies for the edit history

    @Override
    public boolean isCreateCopy() {
        return createCopy;
    }

    @Override
    public int setCreateCopy(boolean createCopy) {
        this.createCopy = createCopy;
        copyKey = createCopy ? COPY_KEYS.incrementAndGet() : -1;
        return copyKey;
    }

    @Override
    public IChunkGet getCopy(int key) {
        return copies.remove(key);
    }

    // ----- Writing

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Future<T>> T call(IQueueExtent<? extends IChunk> owner, IChunkSet set, Runnable finalize) {
        boolean editEntities =
                !set.entities().isEmpty() || !set.getEntityRemoves().isEmpty();
        java.util.function.Consumer<Map<UUID, FaweCompoundTag>> write = originals -> {
            if (createCopy) {
                OpenBukkitGetBlocks copy = new OpenBukkitGetBlocks(adapter, world, worldId, chunkX, chunkZ, snapshot());
                copy.tiles = new HashMap<>(tiles());
                copy.savedEntities = originals;
                copies.put(copyKey, copy);
            }
            writeBlocks(set);
        };
        try {
            if (editEntities) {
                adapter.applyEntities(world, set.entities(), set.getEntityRemoves(), write);
            } else {
                write.accept(Map.of());
            }
        } finally {
            synchronized (this) {
                snapshot = null;
                tiles = null;
                reset();
            }
        }
        if (finalize != null) {
            finalize.run();
        }
        return (T) (Future<?>) CompletableFuture.completedFuture(null);
    }

    private void writeBlocks(IChunkSet set) {
        List<Integer> ys = new ArrayList<>();
        List<char[]> blocks = new ArrayList<>();
        List<int[]> biomes = new ArrayList<>();
        BiomeType[][] setBiomes = set.hasBiomes() ? set.getBiomes() : null;
        for (int layer = getMinSectionPosition(); layer <= getMaxSectionPosition(); layer++) {
            int index = layer - set.getMinSectionPosition();
            char[] data = set.hasSection(layer) ? set.loadIfPresent(layer) : null;
            BiomeType[] cells = setBiomes == null || index < 0 || index >= setBiomes.length ? null : setBiomes[index];
            if (data == null && cells == null) {
                continue;
            }
            ys.add(layer);
            blocks.add(data);
            biomes.add(cells == null ? null : adapter.serverBiomes(cells));
        }
        byte[] blockEntities = blockEntities(set.tiles());
        boolean update = set.getSideEffectSet().shouldApply(SideEffect.NEIGHBORS);
        if (!ys.isEmpty() || blockEntities.length > 0) {
            int[] y = ys.stream().mapToInt(Integer::intValue).toArray();
            BatchChunks.write(
                    adapter,
                    worldId,
                    chunkX,
                    chunkZ,
                    y,
                    blocks.toArray(char[][]::new),
                    biomes.toArray(int[][]::new),
                    blockEntities,
                    update);
        }
    }

    /** FAWE's block entities of a set as binary NBT with absolute positions; empty for none. */
    private byte[] blockEntities(Map<BlockVector3, FaweCompoundTag> tiles) {
        if (tiles == null || tiles.isEmpty()) {
            return new byte[0];
        }
        LinListTag.Builder<LinCompoundTag> list = LinListTag.builder(LinTagType.compoundTag());
        for (var e : tiles.entrySet()) {
            BlockVector3 p = e.getKey();
            int x = (chunkX << 4) + (p.x() & 15);
            int z = (chunkZ << 4) + (p.z() & 15);
            list.add(e.getValue().linTag().toBuilder()
                    .put("x", LinIntTag.of(x))
                    .put("y", LinIntTag.of(p.y()))
                    .put("z", LinIntTag.of(z))
                    .build());
        }
        LinCompoundTag root =
                LinCompoundTag.builder().put(BLOCK_ENTITIES, list.build()).build();
        return new LinRootEntry("", root).writeToArray();
    }

    @Override
    public boolean trim(boolean aggressive) {
        if (savedEntities == null) {
            synchronized (this) {
                snapshot = null;
                tiles = null;
            }
        }
        return super.trim(aggressive);
    }
}
