// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.chunk_system.level.entity;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.phys.AABB;

/**
 * Paper's entity lookup of a level ({@code Level.moonrise$getEntityLookup()}, MythicMobs and
 * BetterModel find entities with it): the level's entities by id and UUID, in a box, and per
 * chunk ({@link #getChunk}). On a world's shadow level these are the entities' mirrors.
 */
public final class EntityLookup implements LevelEntityGetter<Entity> {
    private final Level level;

    public EntityLookup(Level level) {
        this.level = level;
    }

    @Override
    public Entity get(int id) {
        return level.getEntity(id);
    }

    @Override
    public Entity get(UUID uuid) {
        return level instanceof ServerLevel server ? server.getEntity(uuid) : null;
    }

    @Override
    public Iterable<Entity> getAll() {
        return org.openbukkit.nms.PaperMembers.entities(level);
    }

    @Override
    public <U extends Entity> void get(EntityTypeTest<Entity, U> test, AbortableIterationConsumer<U> consumer) {
        for (Entity e : getAll()) {
            U cast = test.tryCast(e);
            if (cast != null && consumer.accept(cast).shouldAbort()) {
                return;
            }
        }
    }

    @Override
    public void get(AABB box, Consumer<Entity> consumer) {
        for (Entity e : getAll()) {
            if (e.getBoundingBox().intersects(box)) {
                consumer.accept(e);
            }
        }
    }

    @Override
    public <U extends Entity> void get(
            EntityTypeTest<Entity, U> test, AABB box, AbortableIterationConsumer<U> consumer) {
        for (Entity e : getAll()) {
            U cast = e.getBoundingBox().intersects(box) ? test.tryCast(e) : null;
            if (cast != null && consumer.accept(cast).shouldAbort()) {
                return;
            }
        }
    }

    /**
     * Adds an entity a plugin made to the level without a spawn event (GSit's seats): spawned in
     * Soulshale's world; false when it is not added (a player, removed, or not of this level).
     */
    public boolean addNewEntity(Entity entity) {
        return org.openbukkit.nms.PaperMembers.addNewEntity(level, entity);
    }

    /** As {@link #addNewEntity(Entity)}; {@code fromDisk} (an entity read from a save) changes nothing here. */
    public boolean addNewEntity(Entity entity, boolean fromDisk) {
        return addNewEntity(entity);
    }

    /** The entities of a loaded chunk; null when the chunk is not loaded. */
    public ChunkEntitySlices getChunk(int chunkX, int chunkZ) {
        return org.openbukkit.nms.PaperMembers.chunkNow(level, chunkX, chunkZ) == null
                ? null
                : new ChunkEntitySlices(level, chunkX, chunkZ);
    }
}
