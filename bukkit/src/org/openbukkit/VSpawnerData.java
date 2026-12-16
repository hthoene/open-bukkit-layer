// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.spawner.SpawnRule;
import org.bukkit.block.spawner.SpawnerEntry;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.spawner.BaseSpawner;

/** The shared SpawnData codec of ordinary, minecart and trial spawners. */
public interface VSpawnerData extends BaseSpawner {
    Object spawnTag(String key);

    void spawnTag(String key, Object value);

    @Override
    default EntitySnapshot getSpawnedEntity() {
        return snapshot(spawnTag("SpawnData"));
    }

    private static EntitySnapshot snapshot(Object data) {
        if (!(data instanceof Map<?, ?> d)
                || !(d.get("entity") instanceof Map<?, ?> entity)
                || !(entity.get("id") instanceof String id)) return null;
        NamespacedKey key = NamespacedKey.fromString(id);
        var type = key == null ? null : Registry.ENTITY_TYPE.get(key);
        if (type == null) return null;
        var copy = new LinkedHashMap<>(entity);
        copy.remove("id");
        copy.remove("UUID");
        copy.remove("Pos");
        return new VEntityMore.Snapshot(type, Snbt.write(copy));
    }

    @Override
    default void setSpawnedEntity(EntitySnapshot snapshot) {
        setSpawnedEntity(snapshot == null ? null : new SpawnerEntry(snapshot, 1, null));
    }

    @Override
    default void setSpawnedEntity(SpawnerEntry entry) {
        if (this instanceof org.bukkit.spawner.TrialSpawnerConfiguration) {
            setPotentialSpawns(entry == null ? List.of() : List.of(entry));
        } else {
            spawnTag("SpawnData", entry == null ? Map.of("entity", Map.of()) : data(entry));
            spawnTag("SpawnPotentials", List.of());
        }
    }

    @Override
    default void addPotentialSpawn(EntitySnapshot snapshot, int weight, SpawnRule rule) {
        addPotentialSpawn(new SpawnerEntry(snapshot, weight, rule));
    }

    @Override
    default void addPotentialSpawn(SpawnerEntry entry) {
        List<Object> entries = new ArrayList<>(VTileState.list(spawnTag("SpawnPotentials")));
        entries.add(weighted(entry));
        spawnTag("SpawnPotentials", entries);
    }

    @Override
    default void setPotentialSpawns(Collection<SpawnerEntry> entries) {
        spawnTag("SpawnPotentials", entries.stream().map(VSpawnerData::weighted).toList());
    }

    private static Map<String, Object> weighted(SpawnerEntry entry) {
        if (entry.getSpawnWeight() < 1) throw new IllegalArgumentException("Weight must be positive");
        return Map.of("weight", entry.getSpawnWeight(), "data", data(entry));
    }

    private static Map<String, Object> data(SpawnerEntry entry) {
        EntitySnapshot snapshot = entry.getSnapshot();
        var entity = new LinkedHashMap<>(Snbt.compound(snapshot.getAsString()));
        entity.remove("UUID");
        entity.remove("Pos");
        entity.put("id", snapshot.getEntityType().getKey().toString());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("entity", entity);
        SpawnRule rule = entry.getSpawnRule();
        if (rule != null) {
            data.put(
                    "custom_spawn_rules",
                    Map.of(
                            "block_light_limit",
                                    Map.of(
                                            "min_inclusive",
                                            rule.getMinBlockLight(),
                                            "max_inclusive",
                                            rule.getMaxBlockLight()),
                            "sky_light_limit",
                                    Map.of(
                                            "min_inclusive",
                                            rule.getMinSkyLight(),
                                            "max_inclusive",
                                            rule.getMaxSkyLight())));
        }
        var equipment = entry.getEquipment();
        if (equipment != null && equipment.getEquipmentLootTable() != null) {
            Map<String, Float> chances = new LinkedHashMap<>();
            if (equipment.getDropChances() != null) {
                equipment.getDropChances().forEach((slot, value) -> chances.put(VMoreComponents.slot(slot), value));
            }
            data.put(
                    "equipment",
                    Map.of(
                            "loot_table",
                            equipment.getEquipmentLootTable().getKey().toString(),
                            "slot_drop_chances",
                            chances));
        }
        return data;
    }

    @Override
    default List<SpawnerEntry> getPotentialSpawns() {
        List<SpawnerEntry> result = new ArrayList<>();
        for (Object o : VTileState.list(spawnTag("SpawnPotentials"))) {
            if (!(o instanceof Map<?, ?> entry) || !(entry.get("data") instanceof Map<?, ?> d)) continue;
            EntitySnapshot entity = snapshot(d);
            if (entity == null) continue;
            int weight = entry.get("weight") instanceof Number n ? n.intValue() : 1;
            SpawnRule rule = null;
            if (d.get("custom_spawn_rules") instanceof Map<?, ?> rules) {
                Object block = rules.get("block_light_limit");
                Object sky = rules.get("sky_light_limit");
                rule = new SpawnRule(light(block, true), light(block, false), light(sky, true), light(sky, false));
            }
            result.add(new SpawnerEntry(entity, weight, rule, equipment(d.get("equipment"))));
        }
        return result;
    }

    private static int light(Object limit, boolean min) {
        Object value = limit instanceof Map<?, ?> range ? range.get(min ? "min_inclusive" : "max_inclusive") : limit;
        return value instanceof Number n ? n.intValue() : min ? 0 : 15;
    }

    private static SpawnerEntry.Equipment equipment(Object data) {
        if (!(data instanceof Map<?, ?> e)) return null;
        var table = VTrialBlocks.lootTable(e.get("loot_table"));
        if (table == null) return null;
        var chances = new EnumMap<EquipmentSlot, Float>(EquipmentSlot.class);
        Object all = e.get("slot_drop_chances");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            Object value = all instanceof Map<?, ?> map ? map.get(VMoreComponents.slot(slot)) : all;
            if (value instanceof Number n) chances.put(slot, n.floatValue());
        }
        return new SpawnerEntry.Equipment(table, chances);
    }
}
