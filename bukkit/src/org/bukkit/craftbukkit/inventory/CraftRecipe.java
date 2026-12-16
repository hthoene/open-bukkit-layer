// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.recipe.CookingBookCategory;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.openbukkit.NmsMode;

public interface CraftRecipe extends Recipe {
    default void addToRecipeManager() {
        Bukkit.addRecipe(this);
    }

    static CookingBookCategory getCategory(net.minecraft.world.item.crafting.CookingBookCategory category) {
        return CookingBookCategory.valueOf(category.name());
    }

    static net.minecraft.world.item.crafting.CookingBookCategory getCategory(CookingBookCategory category) {
        return net.minecraft.world.item.crafting.CookingBookCategory.valueOf(category.name());
    }

    static CraftingBookCategory getCategory(net.minecraft.world.item.crafting.CraftingBookCategory category) {
        return CraftingBookCategory.valueOf(category.name());
    }

    static net.minecraft.world.item.crafting.CraftingBookCategory getCategory(CraftingBookCategory category) {
        return net.minecraft.world.item.crafting.CraftingBookCategory.valueOf(category.name());
    }

    static Optional<Ingredient> toPossibleIngredient(RecipeChoice choice, boolean required) {
        return Optional.ofNullable(toIngredient(choice, required));
    }

    static Ingredient toIngredient(RecipeChoice choice, boolean required) {
        if (choice == null || choice == RecipeChoice.empty()) {
            if (required) {
                throw new IllegalArgumentException("Expected a non-empty recipe choice");
            }
            return null;
        }
        if (choice instanceof RecipeChoice.MaterialChoice materials) {
            return Ingredient.of(materials.getChoices().stream().map(CraftMagicNumbers::getItem));
        }
        if (choice instanceof RecipeChoice.ExactChoice exact) {
            return (Ingredient) org.openbukkit.nms.PaperBridge.ofStacks(
                    exact.getChoices().stream().map(CraftItemStack::asNMSCopy).toList());
        }
        throw new IllegalArgumentException(
                "Unsupported recipe choice " + choice.getClass().getName());
    }

    /** A recipe choice of a Mojang ingredient: its exact stacks ({@code Ingredient.ofStacks}), else its items. */
    static RecipeChoice toChoice(Ingredient ingredient) {
        if (ingredient == null) {
            return RecipeChoice.empty();
        }
        List<ItemStack> stacks = org.openbukkit.nms.PaperBridge.stacks(ingredient);
        if (stacks != null && !stacks.isEmpty()) {
            return new RecipeChoice.ExactChoice(
                    stacks.stream().map(st -> NmsMode.toBukkit(st, false)).toList());
        }
        List<org.bukkit.Material> materials = ingredient
                .items()
                .map(item -> item.unwrapKey()
                        .map(k ->
                                org.bukkit.Material.matchMaterial(k.identifier().toString()))
                        .orElse(null))
                .filter(java.util.Objects::nonNull)
                .toList();
        return materials.isEmpty() ? RecipeChoice.empty() : new RecipeChoice.MaterialChoice(materials);
    }
}
