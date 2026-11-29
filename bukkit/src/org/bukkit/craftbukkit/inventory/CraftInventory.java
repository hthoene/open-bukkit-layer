// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import dev.soulshale.bukkit.VMojangInventory;

/**
 * Compatibility name of an inventory over one of Mojang's containers (NMS mode): plugins wrap
 * their own containers in it (InvSee++'s spectator inventories extend it) and reach the
 * container through {@link #getInventory()}.
 */
public class CraftInventory extends VMojangInventory {
    public CraftInventory(net.minecraft.world.Container inventory) {
        super(inventory);
    }

    public net.minecraft.world.Container getInventory() {
        return (net.minecraft.world.Container) container;
    }
}
