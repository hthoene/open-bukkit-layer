// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.openbukkit.VMojangInventory;

/**
 * Compatibility name of an inventory over one of Mojang's containers (NMS mode): plugins wrap
 * their own containers in it (InvSee++'s spectator inventories extend it) and reach the
 * container through {@link #getInventory()}. Two inventories over the same container are equal
 * (as Paper's: plugins look their menus up by the inventory of the menu's view).
 */
public class CraftInventory extends VMojangInventory {
    public CraftInventory(net.minecraft.world.Container inventory) {
        super(inventory);
    }

    public net.minecraft.world.Container getInventory() {
        return (net.minecraft.world.Container) container;
    }

    @Override
    public boolean equals(Object o) {
        return o == this || o instanceof CraftInventory other && other.getInventory() == getInventory();
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(getInventory());
    }
}
