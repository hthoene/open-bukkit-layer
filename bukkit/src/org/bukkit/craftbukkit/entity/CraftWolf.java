// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Compatibility name: only the conversion of Wolf.Variant between Bukkit and Mojang (NMS mode). */
public final class CraftWolf {
    private CraftWolf() {}

    /** Bukkit's Wolf.Variant and Mojang's holders of `wolf_variant`. */
    public static final class CraftVariant {
        private CraftVariant() {}

        public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Wolf.Variant value) {
            return CraftVariants.toHolder("wolf_variant", value);
        }

        public static org.bukkit.entity.Wolf.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
            return CraftVariants.toBukkit(RegistryKey.WOLF_VARIANT, "wolf_variant", holder);
        }
    }
}
