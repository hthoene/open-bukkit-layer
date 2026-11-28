// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import dev.vanillite.bukkit.NmsMode;
import net.minecraft.core.registries.BuiltInRegistries;
import org.bukkit.Material;

/** Compatibility name: Bukkit's {@link Material} and Mojang's items and blocks by their keys (NMS mode). */
public final class CraftMagicNumbers {
    private CraftMagicNumbers() {}

    public static net.minecraft.world.item.Item getItem(Material material) {
        NmsMode.require("CraftMagicNumbers.getItem");
        return material == null ? null : BuiltInRegistries.ITEM.getValue(CraftNamespacedKey.toMinecraft(material.getKey()));
    }

    public static net.minecraft.world.level.block.Block getBlock(Material material) {
        NmsMode.require("CraftMagicNumbers.getBlock");
        return material == null ? null : BuiltInRegistries.BLOCK.getValue(CraftNamespacedKey.toMinecraft(material.getKey()));
    }

    public static Material getMaterial(net.minecraft.world.item.Item item) {
        return Material.matchMaterial(BuiltInRegistries.ITEM.getKey(item).toString());
    }

    public static Material getMaterial(net.minecraft.world.level.block.Block block) {
        return Material.matchMaterial(BuiltInRegistries.BLOCK.getKey(block).toString());
    }

    public static net.minecraft.world.level.block.state.BlockState getBlockState(Material material) {
        net.minecraft.world.level.block.Block block = getBlock(material);
        return block == null ? null : block.defaultBlockState();
    }
}
