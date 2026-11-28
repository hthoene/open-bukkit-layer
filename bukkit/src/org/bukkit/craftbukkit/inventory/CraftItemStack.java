// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import dev.vanillite.bukkit.NmsMode;
import org.bukkit.inventory.ItemStack;

/**
 * Compatibility name of the server's item stacks (every stack the layer creates is one) and the
 * conversions plugins use between Bukkit's and Mojang's {@code ItemStack} (NMS mode). The
 * conversion goes through Vanilla's item format (SNBT), so components are exact. A "mirror" is
 * a copy: changing the Mojang stack afterwards does not change the Bukkit one.
 */
public abstract class CraftItemStack extends ItemStack {
    protected CraftItemStack() {}

    public static net.minecraft.world.item.ItemStack asNMSCopy(ItemStack stack) {
        NmsMode.require("CraftItemStack.asNMSCopy");
        return (net.minecraft.world.item.ItemStack) NmsMode.toMojang(stack);
    }

    public static ItemStack asBukkitCopy(net.minecraft.world.item.ItemStack stack) {
        NmsMode.require("CraftItemStack.asBukkitCopy");
        return NmsMode.toBukkit(stack);
    }

    public static CraftItemStack asCraftMirror(net.minecraft.world.item.ItemStack stack) {
        return (CraftItemStack) asBukkitCopy(stack);
    }

    public static CraftItemStack asCraftCopy(ItemStack stack) {
        return (CraftItemStack) NmsMode.copy(stack);
    }

    public static CraftItemStack asNewCraftStack(net.minecraft.world.item.Item item) {
        return asCraftMirror(new net.minecraft.world.item.ItemStack(item));
    }

    public static net.minecraft.world.item.ItemStack unwrap(ItemStack stack) {
        return asNMSCopy(stack);
    }
}
