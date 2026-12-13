// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.Material;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;
import org.bukkit.inventory.ItemType;

/** Compatibility name: Bukkit's item types and materials and Mojang's items (NMS mode). */
public final class CraftItemType {
    private CraftItemType() {}

    public static net.minecraft.world.item.Item bukkitToMinecraft(Material material) {
        return CraftMagicNumbers.getItem(material);
    }

    public static Material minecraftToBukkit(net.minecraft.world.item.Item item) {
        return CraftMagicNumbers.getMaterial(item);
    }

    public static net.minecraft.world.item.Item bukkitToMinecraftNew(ItemType type) {
        return bukkitToMinecraft(type.asMaterial());
    }

    public static ItemType minecraftToBukkitNew(net.minecraft.world.item.Item item) {
        Material material = minecraftToBukkit(item);
        return material == null ? null : material.asItemType();
    }
}
