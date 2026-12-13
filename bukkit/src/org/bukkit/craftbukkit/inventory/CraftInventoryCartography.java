// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.CartographyInventory;

/**
 * Compatibility name of the inventory of a cartography table menu (NMS mode): its map and paper
 * slots and the result. Plugins build the inventories of their own menus with it
 * (InventoryFramework).
 */
public class CraftInventoryCartography extends CraftResultInventory implements CartographyInventory {
    public CraftInventoryCartography(
            net.minecraft.world.Container inventory, net.minecraft.world.Container resultInventory) {
        super(inventory, resultInventory);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.CARTOGRAPHY;
    }
}
