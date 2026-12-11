// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;

/**
 * The entities of a shadow level as plugins and Mojang's code list them
 * ({@code level.entityManager.getEntityGetter()}, {@code ServerLevel.getEntities()}): the mirrors
 * of Soulshale's entities in that world. Lookups by id or UUID find the mirrors that exist;
 * listing all asks Soulshale for the world's entities (or, where this thread may not read them,
 * the mirrors that exist).
 */
final class ShadowEntities implements LevelEntityGetter<Entity> {
    private final ShadowLevel level;

    private ShadowEntities(ShadowLevel level) {
        this.level = level;
    }

    /** Gives a new shadow level its entity manager shell whose getter is this. */
    static void install(ShadowLevel level) {
        PersistentEntitySectionManager<?> manager = ShadowEntityManager.create();
        Fields.set(manager, PersistentEntitySectionManager.class, "entityGetter", new ShadowEntities(level));
        Fields.set(level, ServerLevel.class, "entityManager", manager);
    }

    private Entity here(Entity e) {
        return e != null && e.level() == level ? e : null;
    }

    @Override
    public Entity get(int id) {
        return here(Mirrors.byNetworkId(id));
    }

    @Override
    public Entity get(UUID id) {
        return here(Mirrors.byUuid(id));
    }

    @Override
    public Iterable<Entity> getAll() {
        return list(null);
    }

    /** The world's entities, or those near a box (Soulshale finds them: no mirror is made for the others). */
    private List<Entity> list(AABB bb) {
        List<Object> all = Nms.host()
                .entities(
                        level.dimensionName(),
                        bb == null ? null : new double[] {bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ});
        if (all == null) {
            return Mirrors.in(level);
        }
        List<Entity> out = new ArrayList<>(all.size());
        for (Object e : all) {
            out.add((Entity) e);
        }
        return out;
    }

    @Override
    public <U extends Entity> void get(EntityTypeTest<Entity, U> type, AbortableIterationConsumer<U> consumer) {
        for (Entity e : getAll()) {
            U u = type.tryCast(e);
            if (u != null && consumer.accept(u).shouldAbort()) {
                return;
            }
        }
    }

    @Override
    public void get(AABB bb, Consumer<Entity> output) {
        for (Entity e : list(bb)) {
            if (e.getBoundingBox().intersects(bb)) {
                output.accept(e);
            }
        }
    }

    @Override
    public <U extends Entity> void get(
            EntityTypeTest<Entity, U> type, AABB bb, AbortableIterationConsumer<U> consumer) {
        for (Entity e : list(bb)) {
            U u = type.tryCast(e);
            if (u != null
                    && e.getBoundingBox().intersects(bb)
                    && consumer.accept(u).shouldAbort()) {
                return;
            }
        }
    }
}
