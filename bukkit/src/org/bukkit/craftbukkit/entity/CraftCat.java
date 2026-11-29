// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;

/** Compatibility name: only the conversion of Cat.Type between Bukkit and Mojang (NMS mode). */
public final class CraftCat {
    private CraftCat() {}

    /** Bukkit's Cat.Type and Mojang's holders of `cat_variant`. */
    public static final class CraftType {
        private CraftType() {}

        public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(org.bukkit.entity.Cat.Type value) {
            return CraftVariants.toHolder("cat_variant", value);
        }

        public static org.bukkit.entity.Cat.Type minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
            return CraftVariants.toBukkit(RegistryKey.CAT_VARIANT, "cat_variant", holder);
        }
    }
}
