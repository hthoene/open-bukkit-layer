// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.NmsMode;
import org.openbukkit.VItemStack;

/**
 * Compatibility name of the server's item stacks in NMS mode (every stack the layer creates then
 * is one) and the conversions plugins use between Bukkit's and Mojang's {@code ItemStack}.
 *
 * <p>In NMS mode every stack has a {@link #handle}: Mojang's stack with the same item, count and
 * components, which plugins read and change directly (NBT-API, MythicMobs). Both sides stay
 * equal: a change through the Bukkit API is written into the handle at once, and a change to
 * the handle is read back the next time the Bukkit side is used. A mirror
 * ({@link #asCraftMirror}) shares Mojang's stack; a copy does not. Without NMS mode the layer
 * makes plain {@link VItemStack}s and never links this class; its code makes the JVM resolve no
 * Mojang type either (Mojang-typed work goes through {@link NmsMode}), so loading it by name is
 * safe.
 */
@org.bukkit.configuration.serialization.DelegateDeserialization(ItemStack.class)
public final class CraftItemStack extends VItemStack {
    /** Mojang's stack this one is kept equal to; null until the shadow server runs. */
    public net.minecraft.world.item.ItemStack handle;

    public CraftItemStack(Material type, int amount) {
        super(type, amount);
    }

    @Override
    protected boolean hasHandle() {
        return handle != null;
    }

    public static net.minecraft.world.item.ItemStack asNMSCopy(ItemStack stack) {
        NmsMode.require("CraftItemStack.asNMSCopy");
        return (net.minecraft.world.item.ItemStack) NmsMode.toMojang(stack);
    }

    /** Mojang's immutable template of a Bukkit stack (item, count, components); an empty stack has none and throws. */
    public static net.minecraft.world.item.ItemStackTemplate asTemplate(ItemStack stack) {
        return net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(asNMSCopy(stack));
    }

    @Override
    public CraftItemStack clone() {
        return (CraftItemStack) super.clone();
    }

    public static ItemStack asBukkitCopy(net.minecraft.world.item.ItemStack stack) {
        NmsMode.require("CraftItemStack.asBukkitCopy");
        return NmsMode.toBukkit(stack, false);
    }

    public static ItemStack asBukkitCopy(net.minecraft.world.item.ItemInstance stack) {
        NmsMode.require("CraftItemStack.asBukkitCopy");
        return NmsMode.toBukkit(org.openbukkit.nms.Items.of(stack), false);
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
        NmsMode.require("CraftItemStack.asNewCraftStack");
        return asCraftMirror((net.minecraft.world.item.ItemStack) NmsMode.newMojangStack(item));
    }

    public static net.minecraft.world.item.ItemStack unwrap(ItemStack stack) {
        NmsMode.require("CraftItemStack.unwrap");
        return (net.minecraft.world.item.ItemStack) NmsMode.handle(stack);
    }

    /** CraftBukkit's meta of a Mojang stack (AxRewards, AxVaults): a copy, as there. */
    public static org.bukkit.inventory.meta.ItemMeta getItemMeta(net.minecraft.world.item.ItemStack stack) {
        return asCraftMirror(stack).getItemMeta();
    }

    /** CraftBukkit's {@code hasItemMeta} of a Mojang stack. */
    public static boolean hasItemMeta(net.minecraft.world.item.ItemStack stack) {
        return asCraftMirror(stack).hasItemMeta();
    }

    /** CraftBukkit's {@code setItemMeta} of a Mojang stack: written into that stack (a mirror shares it). */
    public static boolean setItemMeta(
            net.minecraft.world.item.ItemStack stack, org.bukkit.inventory.meta.ItemMeta meta) {
        return asCraftMirror(stack).setItemMeta(meta);
    }
}
