// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

/**
 * Compatibility name of an enchanting table's inventory (NMS mode): plugins test
 * for it to find the input slots of a player's open menu; the layer's own menus are not
 * Mojang's, so none of them is one.
 */
public class CraftInventoryEnchanting extends CraftInventory {
    public CraftInventoryEnchanting(net.minecraft.world.Container inventory) {
        super(inventory);
    }
}
