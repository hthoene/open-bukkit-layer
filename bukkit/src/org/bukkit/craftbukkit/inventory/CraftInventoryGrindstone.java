// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.GrindstoneInventory;

/**
 * Compatibility name of the inventory of a grindstone menu (NMS mode): its two input slots and the
 * result. Plugins build the inventories of their own menus with it (InventoryFramework).
 */
public class CraftInventoryGrindstone extends CraftResultInventory implements GrindstoneInventory {
    public CraftInventoryGrindstone(
            net.minecraft.world.Container inventory, net.minecraft.world.Container resultInventory) {
        super(inventory, resultInventory);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.GRINDSTONE;
    }
}
