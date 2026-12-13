// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

import org.bukkit.Material;
import org.bukkit.block.BlockType;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;

/** Compatibility name: Bukkit's block types and materials and Mojang's blocks (NMS mode). */
public final class CraftBlockType {
    private CraftBlockType() {}

    public static net.minecraft.world.level.block.Block bukkitToMinecraft(Material material) {
        return CraftMagicNumbers.getBlock(material);
    }

    public static Material minecraftToBukkit(net.minecraft.world.level.block.Block block) {
        return CraftMagicNumbers.getMaterial(block);
    }

    public static net.minecraft.world.level.block.Block bukkitToMinecraftNew(BlockType type) {
        return bukkitToMinecraft(type.asMaterial());
    }

    public static BlockType minecraftToBukkitNew(net.minecraft.world.level.block.Block block) {
        Material material = minecraftToBukkit(block);
        return material == null ? null : material.asBlockType();
    }
}
