// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.LoomInventory;

/**
 * Compatibility name of the inventory of a loom menu (NMS mode): its banner, dye and pattern slots
 * and the result. Plugins build the inventories of their own menus with it (InventoryFramework).
 */
public class CraftInventoryLoom extends CraftResultInventory implements LoomInventory {
    public CraftInventoryLoom(net.minecraft.world.Container inventory, net.minecraft.world.Container resultInventory) {
        super(inventory, resultInventory);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.LOOM;
    }
}
