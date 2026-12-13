// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import org.bukkit.Location;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.SmithingInventory;

/**
 * Compatibility name of the inventory of a smithing table menu (NMS mode): its template, base and
 * addition slots and the result. Plugins build the inventories of their own smithing menus with it
 * (InventoryFramework).
 */
public class CraftInventorySmithing extends CraftResultInventory implements SmithingInventory {
    private final Location location;

    public CraftInventorySmithing(
            Location location,
            net.minecraft.world.Container inventory,
            net.minecraft.world.inventory.ResultContainer resultInventory) {
        super(inventory, resultInventory);
        this.location = location;
    }

    @Override
    public net.minecraft.world.inventory.ResultContainer getResultInventory() {
        return (net.minecraft.world.inventory.ResultContainer) super.getResultInventory();
    }

    @Override
    public Location getLocation() {
        return location;
    }

    @Override
    public ItemStack getResult() {
        return getItem(getSize() - 1);
    }

    @Override
    public void setResult(ItemStack item) {
        setItem(getSize() - 1, item);
    }

    /** The recipe that made the result, as the server's recipe of the same key; null for none. */
    @Override
    public Recipe getRecipe() {
        net.minecraft.world.item.crafting.RecipeHolder<?> used =
                getResultInventory().getRecipeUsed();
        if (used == null) {
            return null;
        }
        org.bukkit.NamespacedKey key =
                org.bukkit.NamespacedKey.fromString(used.id().identifier().toString());
        return key == null ? null : org.bukkit.Bukkit.getRecipe(key);
    }

    @Override
    public InventoryType getType() {
        return InventoryType.SMITHING;
    }
}
