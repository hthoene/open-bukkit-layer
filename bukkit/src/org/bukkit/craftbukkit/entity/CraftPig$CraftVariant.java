// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Pig.Variant and Mojang's holders of `pig_variant` ({@code CraftPig.CraftVariant} to plugins; a top-level
 * class, so that the name {@code CraftPig} stays free for the generated entity class in NMS mode). */
public final class CraftPig$CraftVariant {
    private CraftPig$CraftVariant() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Pig.Variant value) {
        return CraftVariants.toHolder("pig_variant", value);
    }

    public static org.bukkit.entity.Pig.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.PIG_VARIANT, "pig_variant", holder);
    }
}
