// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.StonecutterInventory;

/**
 * Compatibility name of the inventory of a stonecutter menu (NMS mode): its input slot and the
 * result. Plugins build the inventories of their own menus with it (InventoryFramework).
 */
public class CraftInventoryStonecutter extends CraftResultInventory implements StonecutterInventory {
    public CraftInventoryStonecutter(
            net.minecraft.world.Container inventory, net.minecraft.world.Container resultInventory) {
        super(inventory, resultInventory);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.STONECUTTER;
    }
}
