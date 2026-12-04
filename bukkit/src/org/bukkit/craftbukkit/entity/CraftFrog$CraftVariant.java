// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Frog.Variant and Mojang's holders of `frog_variant` ({@code CraftFrog.CraftVariant} to plugins; a top-level
 * class, so that the name {@code CraftFrog} stays free for the generated entity class in NMS mode). */
public final class CraftFrog$CraftVariant {
    private CraftFrog$CraftVariant() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Frog.Variant value) {
        return CraftVariants.toHolder("frog_variant", value);
    }

    public static org.bukkit.entity.Frog.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.FROG_VARIANT, "frog_variant", holder);
    }
}
