// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import net.kyori.adventure.text.Component;
import net.minecraft.world.SimpleContainer;
import org.bukkit.inventory.InventoryHolder;

public class CraftInventoryCustom extends CraftInventory {
    public CraftInventoryCustom(InventoryHolder owner, int size, Component title) {
        super(new MinecraftInventory(owner, size, title));
    }

    public static final class MinecraftInventory extends SimpleContainer {
        private final InventoryHolder owner;
        private final Component title;

        MinecraftInventory(InventoryHolder owner, int size, Component title) {
            super(size);
            this.owner = owner;
            this.title = title;
        }

        public Component title() {
            return title;
        }

        public InventoryHolder getOwner() {
            return owner;
        }
    }
}
