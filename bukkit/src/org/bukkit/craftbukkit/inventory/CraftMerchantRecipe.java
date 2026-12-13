// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;

/**
 * Compatibility name of a trade as Mojang's {@link MerchantOffer} in NMS mode: ProtocolLib converts
 * the trade lists of merchant packets with it ({@link #fromBukkit}, {@link #toMinecraft} and the
 * offer's {@code asBukkit()}). A recipe holds its own values: one made from an offer is a copy of
 * it, and {@link #toMinecraft} makes a new offer of the recipe's current values. Without NMS mode
 * nothing links this class.
 */
public class CraftMerchantRecipe extends MerchantRecipe {
    /** The offer's values: its result, costs, uses, limits, rewards and discounts. */
    @SuppressWarnings("this-escape")
    public CraftMerchantRecipe(MerchantOffer offer) {
        super(
                CraftItemStack.asBukkitCopy(offer.getResult()),
                offer.getUses(),
                offer.getMaxUses(),
                offer.shouldRewardExp(),
                offer.getXp(),
                offer.getPriceMultiplier(),
                offer.getDemand(),
                offer.getSpecialPriceDiff(),
                (boolean) Offer.IGNORE_DISCOUNTS.get(offer));
        addIngredient(CraftItemStack.asBukkitCopy(offer.getItemCostA().itemStack()));
        offer.getItemCostB().ifPresent(b -> addIngredient(CraftItemStack.asBukkitCopy(b.itemStack())));
    }

    @SuppressWarnings("this-escape")
    private CraftMerchantRecipe(MerchantRecipe recipe) {
        super(recipe);
        setIngredients(recipe.getIngredients());
    }

    /** The recipe itself when it is one, else a copy of a Bukkit recipe. */
    public static CraftMerchantRecipe fromBukkit(MerchantRecipe recipe) {
        return recipe instanceof CraftMerchantRecipe craft ? craft : new CraftMerchantRecipe(recipe);
    }

    /**
     * A new offer of the recipe's values: the first ingredient is its first cost, a second one its
     * second; each cost asks for the ingredient's item, count and the components it sets.
     */
    public MerchantOffer toMinecraft() {
        List<ItemStack> ingredients = getIngredients();
        if (ingredients.isEmpty()) {
            throw new IllegalStateException("No offered ingredients");
        }
        Optional<ItemCost> second = ingredients.size() > 1 ? Optional.of(cost(ingredients.get(1))) : Optional.empty();
        MerchantOffer offer = new MerchantOffer(
                cost(ingredients.getFirst()),
                second,
                CraftItemStack.asNMSCopy(getResult()),
                getUses(),
                getMaxUses(),
                getVillagerExperience(),
                getPriceMultiplier(),
                getDemand());
        offer.setSpecialPriceDiff(getSpecialPrice());
        Offer.REWARD_EXP.set(offer, hasExperienceReward());
        Offer.IGNORE_DISCOUNTS.set(offer, shouldIgnoreDiscounts());
        return offer;
    }

    private static ItemCost cost(ItemStack ingredient) {
        net.minecraft.world.item.ItemStack stack = CraftItemStack.asNMSCopy(ingredient);
        return new ItemCost(
                stack.typeHolder(),
                stack.getCount(),
                DataComponentExactPredicate.allOf(
                        PatchedDataComponentMap.fromPatch(DataComponentMap.EMPTY, stack.getComponentsPatch())));
    }

    /** The offer's fields Paper adds or opens (added by NMS mode at run time, so not linked directly). */
    private static final class Offer {
        static final VarHandle REWARD_EXP = field("rewardExp");
        static final VarHandle IGNORE_DISCOUNTS = field("ignoreDiscounts");

        private static VarHandle field(String name) {
            try {
                return MethodHandles.publicLookup().findVarHandle(MerchantOffer.class, name, boolean.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }
}
