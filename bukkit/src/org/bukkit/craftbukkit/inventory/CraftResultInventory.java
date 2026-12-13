// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

/**
 * Compatibility name of the inventory of a menu with a result slot (NMS mode): the input
 * container's slots, then the result container's, as the menu numbers them. Plugins test for it
 * to find the input slots of a player's open menu, and build the inventories of their own
 * workstation menus on it; the layer's own menus are not Mojang's, so none of them is one.
 * Two inventories over the same input container are equal (as Paper's, plugins look their menus
 * up by inventory).
 */
public class CraftResultInventory extends CraftInventory {
    private final net.minecraft.world.Container input;
    private final net.minecraft.world.Container result;

    public CraftResultInventory(net.minecraft.world.Container inventory) {
        super(inventory);
        this.input = inventory;
        this.result = null;
    }

    /** Paper's constructor: the input slots and the result slots of a menu. */
    public CraftResultInventory(
            net.minecraft.world.Container inventory, net.minecraft.world.Container resultInventory) {
        super(new net.minecraft.world.CompoundContainer(inventory, resultInventory));
        this.input = inventory;
        this.result = resultInventory;
    }

    /** The input container (Paper's {@code getInventory()}). */
    @Override
    public net.minecraft.world.Container getInventory() {
        return input;
    }

    public net.minecraft.world.Container getResultInventory() {
        return result;
    }

    public net.minecraft.world.Container getIngredientsInventory() {
        return input;
    }
}
