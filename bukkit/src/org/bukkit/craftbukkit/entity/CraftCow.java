// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Compatibility name: only the conversion of Cow.Variant between Bukkit and Mojang (NMS mode). */
public final class CraftCow {
    private CraftCow() {}

    /** Bukkit's Cow.Variant and Mojang's holders of `cow_variant`. */
    public static final class CraftVariant {
        private CraftVariant() {}

        public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Cow.Variant value) {
            return CraftVariants.toHolder("cow_variant", value);
        }

        public static org.bukkit.entity.Cow.Variant minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
            return CraftVariants.toBukkit(RegistryKey.COW_VARIANT, "cow_variant", holder);
        }
    }
}
