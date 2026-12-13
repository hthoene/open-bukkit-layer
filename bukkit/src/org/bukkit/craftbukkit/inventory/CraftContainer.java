// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.inventory.Inventory;
import org.openbukkit.NmsMode;

/**
 * Compatibility name of CraftBukkit's menus of plugin inventories; plugins use its helper that
 * names Mojang's menu type of an inventory (NMS mode), to open the menu themselves.
 */
public final class CraftContainer {
    private CraftContainer() {}

    /** Mojang's menu type an inventory opens as: storage by its rows, else its workstation's. */
    public static net.minecraft.world.inventory.MenuType<?> getNotchInventoryType(Inventory inventory) {
        NmsMode.require("CraftContainer.getNotchInventoryType");
        String key = switch (inventory.getType()) {
            case PLAYER, CHEST, ENDER_CHEST, BARREL -> "generic_9x" + Math.clamp(inventory.getSize() / 9, 1, 6);
            case WORKBENCH -> "crafting";
            case FURNACE -> "furnace";
            case DISPENSER, DROPPER -> "generic_3x3";
            case ENCHANTING -> "enchantment";
            case BREWING -> "brewing_stand";
            case BEACON -> "beacon";
            case ANVIL -> "anvil";
            case HOPPER -> "hopper";
            case SHULKER_BOX -> "shulker_box";
            case BLAST_FURNACE -> "blast_furnace";
            case LECTERN -> "lectern";
            case SMOKER -> "smoker";
            case LOOM -> "loom";
            case CARTOGRAPHY -> "cartography_table";
            case GRINDSTONE -> "grindstone";
            case STONECUTTER -> "stonecutter";
            case SMITHING -> "smithing";
            case MERCHANT -> "merchant";
            case CRAFTER -> "crafter_3x3";
            default -> "generic_9x3";
        };
        return net.minecraft.core.registries.BuiltInRegistries.MENU.getValue(
                net.minecraft.resources.Identifier.withDefaultNamespace(key));
    }
}
