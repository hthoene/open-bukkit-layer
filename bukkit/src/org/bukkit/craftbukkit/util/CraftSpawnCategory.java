// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import org.bukkit.entity.SpawnCategory;

/**
 * Compatibility name: Bukkit's spawn categories and Mojang's mob categories (NMS mode); plugins
 * find {@link #toBukkit} by reflection (Multiverse-Core maps entity types to categories with it).
 */
public final class CraftSpawnCategory {
    private CraftSpawnCategory() {}

    /** Whether the category has spawn limits and ticks of its own (all but {@link SpawnCategory#MISC}). */
    public static boolean isValidForLimits(SpawnCategory category) {
        return category != null && category != SpawnCategory.MISC;
    }

    public static SpawnCategory toBukkit(net.minecraft.world.entity.MobCategory category) {
        return switch (category) {
            case MONSTER -> SpawnCategory.MONSTER;
            case CREATURE -> SpawnCategory.ANIMAL;
            case AMBIENT -> SpawnCategory.AMBIENT;
            case AXOLOTLS -> SpawnCategory.AXOLOTL;
            case UNDERGROUND_WATER_CREATURE -> SpawnCategory.WATER_UNDERGROUND_CREATURE;
            case WATER_CREATURE -> SpawnCategory.WATER_ANIMAL;
            case WATER_AMBIENT -> SpawnCategory.WATER_AMBIENT;
            case MISC -> SpawnCategory.MISC;
        };
    }

    public static net.minecraft.world.entity.MobCategory toNMS(SpawnCategory category) {
        return switch (category) {
            case MONSTER -> net.minecraft.world.entity.MobCategory.MONSTER;
            case ANIMAL -> net.minecraft.world.entity.MobCategory.CREATURE;
            case AMBIENT -> net.minecraft.world.entity.MobCategory.AMBIENT;
            case AXOLOTL -> net.minecraft.world.entity.MobCategory.AXOLOTLS;
            case WATER_UNDERGROUND_CREATURE -> net.minecraft.world.entity.MobCategory.UNDERGROUND_WATER_CREATURE;
            case WATER_ANIMAL -> net.minecraft.world.entity.MobCategory.WATER_CREATURE;
            case WATER_AMBIENT -> net.minecraft.world.entity.MobCategory.WATER_AMBIENT;
            case MISC -> net.minecraft.world.entity.MobCategory.MISC;
        };
    }
}
