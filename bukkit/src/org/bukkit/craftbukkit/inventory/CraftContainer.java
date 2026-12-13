// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.openbukkit.NmsMode;
import org.openbukkit.VInventoryView;

/**
 * Compatibility name of CraftBukkit's menu of a Bukkit inventory (NMS mode). Plugins use its
 * static {@link #getNotchInventoryType} to send a menu again with a new title (the open screen
 * packet needs the menu type the client shows); the menu itself is not built here.
 */
public final class CraftContainer {
    private CraftContainer() {}

    /**
     * Mojang's menu type that the client shows for {@code inventory} as the top of a view, the
     * one the layer opens it with; {@code generic_9x3} for an inventory without a menu of its own
     * (the player's inventory), as on Paper.
     */
    public static net.minecraft.world.inventory.MenuType<?> getNotchInventoryType(Inventory inventory) {
        NmsMode.require("CraftContainer.getNotchInventoryType");
        org.bukkit.inventory.MenuType type = VInventoryView.menuTypeOf(inventory);
        NamespacedKey key = type != null ? type.getKey() : NamespacedKey.minecraft("generic_9x3");
        Object menu = NmsMode.registryValue("menu", key);
        if (menu == null) {
            throw new IllegalStateException("CraftContainer.getNotchInventoryType: no menu type " + key);
        }
        return (net.minecraft.world.inventory.MenuType<?>) menu;
    }
}
