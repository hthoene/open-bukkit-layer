// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import dev.soulshale.bukkit.NmsMode;
import org.bukkit.NamespacedKey;

/** Compatibility name of the conversion between Mojang's and Bukkit's menu types (NMS mode). */
public final class CraftMenuType {
    private CraftMenuType() {}

    /** Bukkit's menu type of one of Mojang's; null when Bukkit has none of that key. */
    public static org.bukkit.inventory.MenuType minecraftToBukkit(net.minecraft.world.inventory.MenuType<?> type) {
        NamespacedKey key = NmsMode.registryKey("menu", type);
        if (key == null) {
            return null;
        }
        try {
            return org.bukkit.Registry.MENU.get(key);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
