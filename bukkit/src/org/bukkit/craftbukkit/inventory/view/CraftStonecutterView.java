// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.view;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.inventory.view.StonecutterView;

/**
 * Compatibility name of the Bukkit view of one of Mojang's stonecutter menus that a plugin runs
 * (NMS mode): plugins make the views of their own stonecutter menus with it
 * (InventoryFramework). The recipes are the server's of the menu's visible recipes.
 */
public class CraftStonecutterView extends CraftInventoryView implements StonecutterView {
    public CraftStonecutterView(
            HumanEntity player, StonecutterInventory viewing, net.minecraft.world.inventory.StonecutterMenu container) {
        super(player, viewing, container);
    }

    private net.minecraft.world.inventory.StonecutterMenu stonecutter() {
        return (net.minecraft.world.inventory.StonecutterMenu) getHandle();
    }

    @Override
    public StonecutterInventory getTopInventory() {
        return (StonecutterInventory) super.getTopInventory();
    }

    @Override
    public int getSelectedRecipeIndex() {
        return stonecutter().getSelectedRecipeIndex();
    }

    @Override
    public List<StonecuttingRecipe> getRecipes() {
        List<StonecuttingRecipe> out = new ArrayList<>();
        for (var entry : stonecutter().getVisibleRecipes().entries()) {
            entry.recipe().recipe().ifPresent(holder -> {
                NamespacedKey key =
                        NamespacedKey.fromString(holder.id().identifier().toString());
                if (key != null && org.bukkit.Bukkit.getRecipe(key) instanceof StonecuttingRecipe recipe) {
                    out.add(recipe);
                }
            });
        }
        return out;
    }

    @Override
    public int getRecipeAmount() {
        return stonecutter().getVisibleRecipes().size();
    }
}
