// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Bukkit's Cow.Variant and Mojang's holders of `cow_variant` ({@code CraftCow.CraftVariant} to plugins; a top-level
 * class, so that the name {@code CraftCow} stays free for the generated entity class in NMS mode). */
public final class CraftCow$CraftVariant {
    private CraftCow$CraftVariant() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Cow.Variant value) {
        return CraftVariants.toHolder("cow_variant", value);
    }

    public static org.bukkit.entity.Cow.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.COW_VARIANT, "cow_variant", holder);
    }
}
