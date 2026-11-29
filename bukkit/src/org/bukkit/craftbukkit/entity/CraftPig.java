// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Compatibility name: only the conversion of Pig.Variant between Bukkit and Mojang (NMS mode). */
public final class CraftPig {
    private CraftPig() {}

    /** Bukkit's Pig.Variant and Mojang's holders of `pig_variant`. */
    public static final class CraftVariant {
        private CraftVariant() {}

        public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Pig.Variant value) {
            return CraftVariants.toHolder("pig_variant", value);
        }

        public static org.bukkit.entity.Pig.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
            return CraftVariants.toBukkit(RegistryKey.PIG_VARIANT, "pig_variant", holder);
        }
    }
}
