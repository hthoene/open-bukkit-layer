// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.enchantments;

import io.papermc.paper.registry.RegistryKey;
import org.bukkit.craftbukkit.CraftVariants;
import org.bukkit.enchantments.Enchantment;

/** Compatibility name: Bukkit's enchantments and Mojang's holders of `enchantment` (NMS mode). */
public final class CraftEnchantment {
    private CraftEnchantment() {}

    public static net.minecraft.core.Holder<?> bukkitToMinecraftHolder(Enchantment value) {
        return CraftVariants.toHolder("enchantment", value);
    }

    public static Enchantment minecraftHolderToBukkit(net.minecraft.core.Holder<?> holder) {
        return CraftVariants.toBukkit(RegistryKey.ENCHANTMENT, "enchantment", holder);
    }
}
