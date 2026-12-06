// SPDX-License-Identifier: Apache-2.0
package dev.soulshale.nms;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;

/**
 * A loaded chunk of a shadow level as Paper's {@code ServerLevel.getChunkIfLoaded} returns it,
 * made for each call: its block entities ({@code blockEntities}, copies of Soulshale's, see
 * {@link ShadowLevel#getBlockEntity}) and its blocks read from Soulshale, also through its
 * sections ({@link ShadowSection}). It has no palettes, heightmaps or ticks of its own.
 */
final class ShadowChunk extends LevelChunk {
    private LevelChunkSection[] shadowSections;
    private ShadowChunk() {
        super(null, null);
        throw new AssertionError("allocated, never constructed");
    }

    /** The chunk at {@code x, z}; null when Soulshale has not loaded it. */
    static ShadowChunk of(ShadowLevel level, int x, int z) {
        int[] positions = Nms.host().blockEntities(level.dimensionName(), x, z);
        if (positions == null) {
            return null;
        }
        ShadowChunk chunk = Fields.allocate(ShadowChunk.class);
        Fields.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(x, z));
        Fields.set(chunk, ChunkAccess.class, "levelHeightAccessor", level);
        Fields.set(chunk, LevelChunk.class, "level", level);
        Map<BlockPos, BlockEntity> entities = new it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap<>();
        for (int i = 0; i + 2 < positions.length; i += 3) {
            BlockPos pos = new BlockPos(positions[i], positions[i + 1], positions[i + 2]);
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity != null) {
                entities.put(pos, entity);
            }
        }
        Fields.set(chunk, ChunkAccess.class, "blockEntities", entities);
        Object data = Nms.host().newPersistentData();
        if (data != null) {
            // Paper's chunk container (plugins mark chunks in it, Iris its structure sections); per view, empty
            Fields.set(chunk, ChunkAccess.class, "persistentDataContainer", data);
        }
        return chunk;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return getLevel().getBlockState(pos);
    }

    /** Sections that read their blocks from Soulshale (Geyser reads blocks through them). */
    @Override
    public LevelChunkSection[] getSections() {
        LevelChunkSection[] sections = shadowSections;
        if (sections == null) {
            Level level = getLevel();
            ChunkPos pos = getPos();
            sections = new LevelChunkSection[level.getSectionsCount()];
            for (int i = 0; i < sections.length; i++) {
                sections[i] = ShadowSection.of(level, pos.getMinBlockX(),
                        SectionPos.sectionToBlockCoord(level.getMinSectionY() + i), pos.getMinBlockZ());
            }
            shadowSections = sections;
        }
        return sections;
    }

    @Override
    public LevelChunkSection getSection(int index) {
        return getSections()[index];
    }

    /** A section of a {@link ShadowChunk}: its blocks read from Soulshale, no palette of its own. */
    static final class ShadowSection extends LevelChunkSection {
        private Level level;
        private int x;
        private int y;
        private int z;

        private ShadowSection() {
            super(null, null);
            throw new AssertionError("allocated, never constructed");
        }

        static ShadowSection of(Level level, int x, int y, int z) {
            ShadowSection section = Fields.allocate(ShadowSection.class);
            section.level = level;
            section.x = x;
            section.y = y;
            section.z = z;
            return section;
        }

        @Override
        public BlockState getBlockState(int x, int y, int z) {
            return level.getBlockState(new BlockPos(this.x + x, this.y + y, this.z + z));
        }

        @Override
        public FluidState getFluidState(int x, int y, int z) {
            return level.getFluidState(new BlockPos(this.x + x, this.y + y, this.z + z));
        }

        /** Unknown without reading every block: callers read the blocks. */
        @Override
        public boolean hasOnlyAir() {
            return false;
        }
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos, LevelChunk.EntityCreationType creationType) {
        return getBlockEntities().get(pos);
    }
}
