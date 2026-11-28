// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import dev.vanillite.bukkit.NmsMode;
import org.bukkit.inventory.ItemStack;

/**
 * Compatibility name of the server's item stacks (every stack the layer creates is one) and the
 * conversions plugins use between Bukkit's and Mojang's {@code ItemStack} (NMS mode).
 *
 * <p>In NMS mode every stack has a {@link #handle}: Mojang's stack with the same item, count and
 * components, which plugins read and change directly (NBT-API, MythicMobs). Both sides stay
 * equal: a change through the Bukkit API is written into the handle at once, and a change to
 * the handle is read back the next time the Bukkit side is used. A mirror
 * ({@link #asCraftMirror}) shares Mojang's stack; a copy does not. Without NMS mode the handle
 * is null.
 */
public abstract class CraftItemStack extends ItemStack {
    /** NMS mode: Mojang's stack this one is kept equal to; null without NMS mode. */
    public net.minecraft.world.item.ItemStack handle;

    protected CraftItemStack() {}

    public static net.minecraft.world.item.ItemStack asNMSCopy(ItemStack stack) {
        NmsMode.require("CraftItemStack.asNMSCopy");
        return (net.minecraft.world.item.ItemStack) NmsMode.toMojang(stack);
    }

    public static ItemStack asBukkitCopy(net.minecraft.world.item.ItemStack stack) {
        NmsMode.require("CraftItemStack.asBukkitCopy");
        return NmsMode.toBukkit(stack, false);
    }

    public static ItemStack asBukkitCopy(net.minecraft.world.item.ItemInstance stack) {
        NmsMode.require("CraftItemStack.asBukkitCopy");
        return NmsMode.toBukkit(dev.vanillite.nms.Items.of(stack), false);
    }

    public static CraftItemStack asCraftMirror(net.minecraft.world.item.ItemStack stack) {
        NmsMode.require("CraftItemStack.asCraftMirror");
        return (CraftItemStack) NmsMode.toBukkit(stack, true);
    }

    public static ItemStack asBukkitMirror(net.minecraft.world.item.ItemStack stack) {
        return asCraftMirror(stack);
    }

    public static CraftItemStack asCraftCopy(ItemStack stack) {
        return (CraftItemStack) NmsMode.copy(stack);
    }

    public static CraftItemStack getCraftStack(ItemStack stack) {
        return stack instanceof CraftItemStack c ? c : asCraftCopy(stack);
    }

    public static CraftItemStack asNewCraftStack(net.minecraft.world.item.Item item) {
        return asCraftMirror(new net.minecraft.world.item.ItemStack(item));
    }

    public static net.minecraft.world.item.ItemStack unwrap(ItemStack stack) {
        NmsMode.require("CraftItemStack.unwrap");
        return (net.minecraft.world.item.ItemStack) NmsMode.handle(stack);
    }
}
