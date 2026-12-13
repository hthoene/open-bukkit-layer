// SPDX-License-Identifier: GPL-3.0-only
package com.willfp.eco.internal.spigot.proxy.v26_3.common.recipes;

import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Recipe;

/**
 * eco's recipe access of its 26.3 internals, through the Bukkit API: a recipe replaces one with
 * the same key, and players get the new recipes when eco asks for it ({@link #reloadRecipes}).
 */
public final class RecipeManager {
    /** The one instance eco's callers use. */
    public static final RecipeManager INSTANCE = new RecipeManager();

    private RecipeManager() {}

    /** Removes a recipe without sending the players the recipes again. */
    public boolean removeRecipeNoResend(NamespacedKey recipeKey) {
        return Bukkit.getServer().removeRecipe(recipeKey, false);
    }

    /** Adds a recipe (replacing one with the same key) without sending the players the recipes again. */
    public boolean addRecipeNoResend(Recipe recipe) {
        if (recipe instanceof Keyed keyed) {
            removeRecipeNoResend(keyed.getKey());
        }
        return Bukkit.getServer().addRecipe(recipe, false);
    }

    /** Sends the players the recipes again. */
    public void reloadRecipes() {
        Bukkit.getServer().updateRecipes();
    }
}
