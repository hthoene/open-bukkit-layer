// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

/**
 * Compatibility name of a merchant's inventory (NMS mode): plugins test for it to find the
 * trade slots of a player's open menu; the layer's own menus are not Mojang's, so none of them
 * is one.
 */
public class CraftInventoryMerchant extends CraftInventory {
    public CraftInventoryMerchant(net.minecraft.world.inventory.MerchantContainer inventory) {
        super(inventory);
    }

    @Override
    public net.minecraft.world.inventory.MerchantContainer getInventory() {
        return (net.minecraft.world.inventory.MerchantContainer) container;
    }
}
