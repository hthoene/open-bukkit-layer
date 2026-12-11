// SPDX-License-Identifier: GPL-3.0-only
package com.meteordevelopments.duels.util.compat;

import com.meteordevelopments.duels.util.StringUtil;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.inventory.Inventory;
import org.openbukkit.VCustomInventory;

/**
 * Duels' page titles of its menus: the title of a plugin-made inventory, which Duels sets in
 * CraftBukkit's container field, through the layer. Same members as the class it replaces.
 */
public final class Inventories {
    private Inventories() {}

    public static void setTitle(Inventory inventory, String title) {
        if (inventory instanceof VCustomInventory custom) {
            custom.retitle(LegacyComponentSerializer.legacySection()
                    .deserialize(title == null ? "" : StringUtil.color(title)));
        }
    }
}
