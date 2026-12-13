// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Villager.Type and Mojang's `villager_type` ({@code CraftVillager.CraftType} to plugins; a top-level
 * class, so that the name {@code CraftVillager} stays free for the generated entity class in NMS mode). */
public final class CraftVillager$CraftType {
    private CraftVillager$CraftType() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Villager.Type value) {
        return CraftVariants.toHolder("villager_type", value);
    }

    public static org.bukkit.entity.Villager.Type minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.VILLAGER_TYPE, "villager_type", holder);
    }
}
