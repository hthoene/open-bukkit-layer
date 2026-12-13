// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.ItemStack;

/**
 * Compatibility name of an enchanting table's inventory (NMS mode): the item and the lapis slot.
 * Plugins test for it to find the input slots of a player's open menu and build the inventories
 * of their own enchanting menus with it (InventoryFramework); the layer's own menus are not
 * Mojang's, so none of them is one.
 */
public class CraftInventoryEnchanting extends CraftInventory implements EnchantingInventory {
    public CraftInventoryEnchanting(net.minecraft.world.Container inventory) {
        super(inventory);
    }

    @Override
    public void setItem(ItemStack item) {
        setItem(0, item);
    }

    @Override
    public ItemStack getItem() {
        return getItem(0);
    }

    @Override
    public void setSecondary(ItemStack item) {
        setItem(1, item);
    }

    @Override
    public ItemStack getSecondary() {
        return getItem(1);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.ENCHANTING;
    }
}
