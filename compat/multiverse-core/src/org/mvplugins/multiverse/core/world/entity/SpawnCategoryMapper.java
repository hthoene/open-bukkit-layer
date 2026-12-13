// SPDX-License-Identifier: GPL-3.0-only
package org.mvplugins.multiverse.core.world.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.SpawnCategory;
import org.mvplugins.multiverse.external.vavr.control.Option;
import org.openbukkit.NativeAccess;

/**
 * Multiverse's map of entity types to spawn categories, from Soulshale's mob categories instead
 * of Minecraft's internal classes. Same members as the class it replaces, of Multiverse 5.8 and
 * of the versions before, which build the map when the class loads and return the category itself.
 */
public final class SpawnCategoryMapper {
    private static final Map<EntityType, SpawnCategory> entityTypeToSpawnCategoryMap = new EnumMap<>(EntityType.class);
    private static final Map<SpawnCategory, List<EntityType>> spawnCategoryMap = new EnumMap<>(SpawnCategory.class);

    static {
        buildSpawnCategoryMap();
    }

    private SpawnCategoryMapper() {}

    /** Reads every entity type's category. */
    public static void buildSpawnCategoryMap() {
        entityTypeToSpawnCategoryMap.clear();
        spawnCategoryMap.clear();
        for (EntityType type : EntityType.values()) {
            SpawnCategory category = NativeAccess.spawnCategory(type);
            if (category != null) {
                entityTypeToSpawnCategoryMap.put(type, category);
                spawnCategoryMap
                        .computeIfAbsent(category, c -> new ArrayList<>())
                        .add(type);
            }
        }
    }

    static Option<SpawnCategory> getSpawnCategory(EntityType type) {
        return Option.of(entityTypeToSpawnCategoryMap.get(type));
    }

    /**
     * Multiverse before 5.8: the category itself, null when the type has none. The build names it
     * {@code getSpawnCategory} too (scripts/ReturnOverloads.java): it differs only in its return type.
     */
    static SpawnCategory getSpawnCategory$$category(EntityType type) {
        return entityTypeToSpawnCategoryMap.get(type);
    }

    static List<EntityType> getEntityTypes(SpawnCategory category) {
        return spawnCategoryMap.getOrDefault(category, Collections.emptyList());
    }
}
