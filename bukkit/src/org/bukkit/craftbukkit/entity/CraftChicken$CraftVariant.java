// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Chicken.Variant and Mojang's holders of `chicken_variant` ({@code CraftChicken.CraftVariant} to plugins; a top-level
 * class, so that the name {@code CraftChicken} stays free for the generated entity class in NMS mode). */
public final class CraftChicken$CraftVariant {
    private CraftChicken$CraftVariant() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Chicken.Variant value) {
        return CraftVariants.toHolder("chicken_variant", value);
    }

    public static org.bukkit.entity.Chicken.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.CHICKEN_VARIANT, "chicken_variant", holder);
    }
}
