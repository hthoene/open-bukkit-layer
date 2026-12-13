// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.BeaconInventory;
import org.bukkit.inventory.ItemStack;

/**
 * Compatibility name of a beacon menu's inventory (NMS mode): its one payment slot. Plugins build
 * the inventories of their own beacon menus with it (InventoryFramework).
 */
public class CraftInventoryBeacon extends CraftInventory implements BeaconInventory {
    public CraftInventoryBeacon(net.minecraft.world.Container beacon) {
        super(beacon);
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
    public InventoryType getType() {
        return InventoryType.BEACON;
    }
}
