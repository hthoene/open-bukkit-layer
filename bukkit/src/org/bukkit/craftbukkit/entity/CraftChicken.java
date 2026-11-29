// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Compatibility name: only the conversion of Chicken.Variant between Bukkit and Mojang (NMS mode). */
public final class CraftChicken {
    private CraftChicken() {}

    /** Bukkit's Chicken.Variant and Mojang's holders of `chicken_variant`. */
    public static final class CraftVariant {
        private CraftVariant() {}

        public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Chicken.Variant value) {
            return CraftVariants.toHolder("chicken_variant", value);
        }

        public static org.bukkit.entity.Chicken.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
            return CraftVariants.toBukkit(RegistryKey.CHICKEN_VARIANT, "chicken_variant", holder);
        }
    }
}
