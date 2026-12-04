// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Wolf.Variant and Mojang's holders of `wolf_variant` ({@code CraftWolf.CraftVariant} to plugins; a top-level
 * class, so that the name {@code CraftWolf} stays free for the generated entity class in NMS mode). */
public final class CraftWolf$CraftVariant {
    private CraftWolf$CraftVariant() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Wolf.Variant value) {
        return CraftVariants.toHolder("wolf_variant", value);
    }

    public static org.bukkit.entity.Wolf.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.WOLF_VARIANT, "wolf_variant", holder);
    }
}
