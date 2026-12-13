// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Villager.Profession and Mojang's `villager_profession` ({@code CraftVillager.CraftProfession} to plugins; a top-level
 * class, so that the name {@code CraftVillager} stays free for the generated entity class in NMS mode). */
public final class CraftVillager$CraftProfession {
    private CraftVillager$CraftProfession() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Villager.Profession value) {
        return CraftVariants.toHolder("villager_profession", value);
    }

    public static org.bukkit.entity.Villager.Profession minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.VILLAGER_PROFESSION, "villager_profession", holder);
    }
}
