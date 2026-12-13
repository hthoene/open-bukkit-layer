// SPDX-License-Identifier: GPL-3.0-only
package pers.yufiria.craftorithm.recipe.nms.paper;

import io.papermc.paper.potion.PotionMix;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.CampfireRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmithingTransformRecipe;
import org.bukkit.inventory.SmithingTrimRecipe;
import org.bukkit.inventory.SmokingRecipe;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.inventory.TransmuteRecipe;
import org.spigotmc.AsyncCatcher;
import pers.yufiria.craftorithm.crypticlib.CrypticLibPlugin;
import pers.yufiria.craftorithm.crypticlib.lifecycle.LifecyclePhase;
import pers.yufiria.craftorithm.crypticlib.lifecycle.LifecycleSchedule;
import pers.yufiria.craftorithm.crypticlib.lifecycle.LifecycleTask;
import pers.yufiria.craftorithm.crypticlib.lifecycle.LifecycleTaskConfig;
import pers.yufiria.craftorithm.recipe.nms.NmsRecipeAccessor;

/**
 * Craftorithm's recipe access of its Paper internals (26.3 and newer), through the Bukkit API: a
 * recipe replaces one with the same key, brewing recipes become Paper's potion mixes, and players
 * get the new recipes after a change ({@code sync}) or at the end of an update. Craftorithm's own
 * ingredient choices (item ids) reach the server as the Bukkit choice each one stands for.
 */
@LifecycleTaskConfig(schedules = @LifecycleSchedule(phase = LifecyclePhase.LOAD))
public enum NmsRecipeAccessor260300 implements NmsRecipeAccessor, LifecycleTask {
    INSTANCE;

    /** Keys of the recipes added as potion mixes. */
    private final Set<NamespacedKey> mixes = ConcurrentHashMap.newKeySet();

    /** Inside {@link #startRecipeUpdate}/{@link #endRecipeUpdate}: players get the recipes at the end. */
    private volatile boolean updating;

    private volatile boolean changed;

    public NmsRecipeAccessor.RegisterResult registerRecipe(Recipe recipe, boolean sync) {
        if (!(recipe instanceof Keyed keyed)) {
            return NmsRecipeAccessor.RegisterResult.UNSUPPORTED_RECIPE_TYPE;
        }
        AsyncCatcher.catchOp("Recipe Add");
        NamespacedKey key = keyed.getKey();
        remove(key);
        boolean added;
        if (recipe instanceof pers.yufiria.craftorithm.recipe.BrewingRecipe brewing) {
            added = addMix(key, (PotionMix) brewing.toPotionMix());
        } else if (recipe instanceof org.bukkit.inventory.BrewingRecipe brewing) {
            added = addMix(key, new PotionMix(key, brewing.getResult(), brewing.getInput(), brewing.getIngredient()));
        } else {
            added = Bukkit.getServer().addRecipe(withBukkitChoices(recipe), false);
        }
        if (!added) {
            return NmsRecipeAccessor.RegisterResult.UNSUPPORTED_RECIPE_TYPE;
        }
        changed(sync);
        return NmsRecipeAccessor.RegisterResult.SUCCESS;
    }

    public boolean unregisterRecipe(NamespacedKey key, boolean sync) {
        boolean removed = remove(key);
        if (removed) {
            changed(sync);
        }
        return removed;
    }

    public void startRecipeUpdate() {
        updating = true;
    }

    public void endRecipeUpdate() {
        updating = false;
        if (changed) {
            changed = false;
            Bukkit.getServer().updateRecipes();
        }
    }

    /** Nothing to rebuild: the server's recipe manager has the recipes as they were added. */
    public void rebuildRecipes() {}

    /** Nothing to build: the server sends the recipes itself ({@link #syncRecipes()}). */
    public void buildRecipePacket() {}

    /** A joining player gets the server's recipes from the server itself. */
    public boolean syncRecipes(Player player) {
        return true;
    }

    /** Sends every player the recipes again. */
    public void syncRecipes() {
        Bukkit.getServer().updateRecipes();
    }

    public void onLifecycle(CrypticLibPlugin plugin, LifecyclePhase phase) {
        NmsRecipeAccessor.COMPAT.register("V26_3", () -> this);
    }

    /** False when the server takes no potion mixes from plugins. */
    private boolean addMix(NamespacedKey key, PotionMix mix) {
        try {
            Bukkit.getPotionBrewer().addPotionMix(mix);
        } catch (UnsupportedOperationException e) {
            return false;
        }
        mixes.add(key);
        return true;
    }

    /**
     * The recipe with each of Craftorithm's own choices replaced by its Bukkit choice; the recipe
     * itself when it has none (Craftorithm keeps its own object for matching and display).
     */
    private static Recipe withBukkitChoices(Recipe recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            Map<Character, RecipeChoice> choices = shaped.getChoiceMap();
            if (choices.values().stream().noneMatch(NmsRecipeAccessor260300::custom)) {
                return recipe;
            }
            ShapedRecipe copy = new ShapedRecipe(shaped.getKey(), shaped.getResult());
            copy.shape(shaped.getShape());
            choices.forEach((symbol, choice) -> {
                if (choice != null) {
                    copy.setIngredient(symbol, bukkit(choice));
                }
            });
            copy.setGroup(shaped.getGroup());
            copy.setCategory(shaped.getCategory());
            return copy;
        }
        if (recipe instanceof ShapelessRecipe shapeless) {
            if (shapeless.getChoiceList().stream().noneMatch(NmsRecipeAccessor260300::custom)) {
                return recipe;
            }
            ShapelessRecipe copy = new ShapelessRecipe(shapeless.getKey(), shapeless.getResult());
            shapeless.getChoiceList().forEach(choice -> copy.addIngredient(bukkit(choice)));
            copy.setGroup(shapeless.getGroup());
            copy.setCategory(shapeless.getCategory());
            return copy;
        }
        if (recipe instanceof CookingRecipe<?> cooking) {
            return custom(cooking.getInputChoice()) ? cooking(cooking) : recipe;
        }
        if (recipe instanceof StonecuttingRecipe cutting && custom(cutting.getInputChoice())) {
            StonecuttingRecipe copy =
                    new StonecuttingRecipe(cutting.getKey(), cutting.getResult(), bukkit(cutting.getInputChoice()));
            copy.setGroup(cutting.getGroup());
            return copy;
        }
        if (recipe instanceof SmithingTransformRecipe smithing
                && (custom(smithing.getTemplate()) || custom(smithing.getBase()) || custom(smithing.getAddition()))) {
            return new SmithingTransformRecipe(
                    smithing.getKey(),
                    smithing.getResult(),
                    bukkit(smithing.getTemplate()),
                    bukkit(smithing.getBase()),
                    bukkit(smithing.getAddition()),
                    smithing.willCopyDataComponents());
        }
        if (recipe instanceof SmithingTrimRecipe trim
                && (custom(trim.getTemplate()) || custom(trim.getBase()) || custom(trim.getAddition()))) {
            return new SmithingTrimRecipe(
                    trim.getKey(),
                    bukkit(trim.getTemplate()),
                    bukkit(trim.getBase()),
                    bukkit(trim.getAddition()),
                    trim.getTrimPattern(),
                    trim.willCopyDataComponents());
        }
        if (recipe instanceof TransmuteRecipe transmute
                && (custom(transmute.getInput()) || custom(transmute.getMaterial()))) {
            TransmuteRecipe copy = new TransmuteRecipe(
                    transmute.getKey(),
                    transmute.getResult().getType(),
                    bukkit(transmute.getInput()),
                    bukkit(transmute.getMaterial()));
            copy.setGroup(transmute.getGroup());
            copy.setCategory(transmute.getCategory());
            return copy;
        }
        return recipe;
    }

    private static Recipe cooking(CookingRecipe<?> cooking) {
        NamespacedKey key = cooking.getKey();
        RecipeChoice input = bukkit(cooking.getInputChoice());
        float experience = cooking.getExperience();
        int time = cooking.getCookingTime();
        CookingRecipe<?> copy;
        if (cooking instanceof BlastingRecipe) {
            copy = new BlastingRecipe(key, cooking.getResult(), input, experience, time);
        } else if (cooking instanceof SmokingRecipe) {
            copy = new SmokingRecipe(key, cooking.getResult(), input, experience, time);
        } else if (cooking instanceof CampfireRecipe) {
            copy = new CampfireRecipe(key, cooking.getResult(), input, experience, time);
        } else if (cooking instanceof FurnaceRecipe) {
            copy = new FurnaceRecipe(key, cooking.getResult(), input, experience, time);
        } else {
            return cooking;
        }
        copy.setGroup(cooking.getGroup());
        copy.setCategory(cooking.getCategory());
        return copy;
    }

    /** Craftorithm's {@code CustomRecipeChoice}; null when Craftorithm has none. */
    private static final Class<?> CUSTOM_CHOICE = customChoice();

    /** Its {@code bukkitChoice()}, taking the choice as a {@link RecipeChoice}. */
    private static final MethodHandle BUKKIT_CHOICE = bukkitChoice();

    private static Class<?> customChoice() {
        try {
            return Class.forName(
                    "pers.yufiria.craftorithm.recipe.ingredient.CustomRecipeChoice",
                    false,
                    NmsRecipeAccessor260300.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static MethodHandle bukkitChoice() {
        if (CUSTOM_CHOICE == null) {
            return null;
        }
        try {
            return MethodHandles.publicLookup()
                    .findVirtual(CUSTOM_CHOICE, "bukkitChoice", MethodType.methodType(RecipeChoice.class))
                    .asType(MethodType.methodType(RecipeChoice.class, RecipeChoice.class));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static boolean custom(RecipeChoice choice) {
        return BUKKIT_CHOICE != null && CUSTOM_CHOICE.isInstance(choice);
    }

    private static RecipeChoice bukkit(RecipeChoice choice) {
        if (!custom(choice)) {
            return choice;
        }
        try {
            return (RecipeChoice) BUKKIT_CHOICE.invokeExact(choice);
        } catch (Throwable e) {
            throw new IllegalStateException("Craftorithm's choice " + choice + " has no Bukkit choice", e);
        }
    }

    private boolean remove(NamespacedKey key) {
        if (mixes.remove(key)) {
            Bukkit.getPotionBrewer().removePotionMix(key);
            return true;
        }
        return Bukkit.getServer().removeRecipe(key, false);
    }

    private void changed(boolean sync) {
        if (updating) {
            changed = true;
        } else if (sync) {
            Bukkit.getServer().updateRecipes();
        }
    }
}
