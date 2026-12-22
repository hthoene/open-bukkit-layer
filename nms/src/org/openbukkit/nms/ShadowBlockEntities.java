// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.util.AbstractMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * {@code LevelChunk.blockEntities} of a kept chunk view: copies of Soulshale's block entities, all
 * read when the first one is asked for and again once something else ran ({@link
 * ChunkEdits#entities}).
 */
final class ShadowBlockEntities extends AbstractMap<BlockPos, BlockEntity> {
    private final ChunkEdits edits;
    private final int chunkX;
    private final int chunkZ;
    private Map<BlockPos, BlockEntity> read;
    private int version;

    ShadowBlockEntities(ChunkEdits edits, int chunkX, int chunkZ) {
        this.edits = edits;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    private Map<BlockPos, BlockEntity> current() {
        if (!edits.owned()) {
            return read == null ? Map.of() : read;
        }
        edits.confirm();
        if (read == null || version != edits.entities()) {
            read = edits.readEntities(chunkX, chunkZ);
            version = edits.entities();
        }
        return read;
    }

    /** Whether {@code entity} itself is what the map holds, without reading anything. */
    boolean holds(BlockEntity entity) {
        return read != null && version == edits.entities() && read.get(entity.getBlockPos()) == entity;
    }

    @Override
    public BlockEntity get(Object pos) {
        return current().get(pos);
    }

    @Override
    public boolean containsKey(Object pos) {
        return current().containsKey(pos);
    }

    @Override
    public BlockEntity put(BlockPos pos, BlockEntity entity) {
        return current().put(pos, entity);
    }

    @Override
    public BlockEntity remove(Object pos) {
        return current().remove(pos);
    }

    @Override
    public Set<Entry<BlockPos, BlockEntity>> entrySet() {
        return current().entrySet();
    }
}
