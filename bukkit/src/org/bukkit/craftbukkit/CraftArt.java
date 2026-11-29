// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Art;

/** Compatibility name: Bukkit's paintings and Mojang's painting variants (NMS mode). */
public final class CraftArt {
    private CraftArt() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(Art art) {
        return CraftVariants.toHolder("painting_variant", art);
    }

    public static Art minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.PAINTING_VARIANT, "painting_variant", holder);
    }
}
