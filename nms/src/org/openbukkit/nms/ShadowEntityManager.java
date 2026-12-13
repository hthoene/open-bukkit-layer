// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * {@code ServerLevel.entityManager} of a shadow level, created without its constructor (its
 * entity getter is {@link ShadowEntities}): an entity
 * a plugin adds ({@code addFreshEntity}, or {@code entityManager.addNewEntity} directly like a sit
 * plugin's seat) is spawned in Soulshale's world with its data and riders, and the plugin's object
 * becomes the mirror of the new entity (and its Bukkit object, {@link NmsHost#adopted}, the new
 * entity's); removing it removes Soulshale's. Players are not added.
 */
final class ShadowEntityManager extends PersistentEntitySectionManager<Entity> {
    private ShadowEntityManager() {
        super(null, null, null);
        throw new AssertionError("allocated, never constructed");
    }

    static ShadowEntityManager create() {
        return Fields.allocate(ShadowEntityManager.class);
    }

    @Override
    public boolean addNewEntity(Entity entity) {
        if (entity instanceof ServerPlayer || entity.isRemoved() || !(entity.level() instanceof ShadowLevel level)) {
            return false;
        }
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        entity.saveWithoutId(out);
        CompoundTag tag = out.buildResult();
        tag.remove("UUID");
        tag.remove("Pos");
        tag.remove("Passengers");
        String type = EntityType.getKey(entity.getType()).toString();
        NmsHost.Entity info = Nms.host()
                .spawnEntity(level.dimensionName(), type, entity.getX(), entity.getY(), entity.getZ(), tag.toString());
        if (info == null) {
            return false;
        }
        Mirrors.adopt(entity, info);
        entity.setLevelCallback(new Callback(info.uuid()));
        Nms.host().adopted(entity);
        for (Entity rider : entity.getPassengers()) {
            Nms.host().mount(rider.getUUID(), info.uuid());
        }
        return true;
    }

    @Override
    public boolean isLoaded(UUID uuid) {
        return Mirrors.byUuid(uuid) != null;
    }

    /** The plugin removed the entity: Soulshale's goes too. */
    private record Callback(UUID uuid) implements EntityInLevelCallback {
        @Override
        public void onMove() {}

        @Override
        public void onRemove(Entity.RemovalReason reason) {
            Mirrors.removed(uuid);
            Nms.host().removeEntity(uuid);
        }
    }
}
