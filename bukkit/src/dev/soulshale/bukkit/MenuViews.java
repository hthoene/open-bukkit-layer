// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import net.kyori.adventure.text.Component;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.inventory.view.EnchantmentView;
import org.bukkit.inventory.view.MerchantView;

/**
 * The typed views of server menus (Paper's {@code AnvilView}, {@code EnchantmentView},
 * {@code MerchantView}): what the menu's events tell is kept in the view, so the events' views
 * answer as on Paper.
 */
final class MenuViews {
    private MenuViews() {}

    /** The view class of a menu's container: a typed one for anvils, enchanting tables and merchants. */
    static Class<? extends VInventoryView> viewClass(Inventory top) {
        if (top instanceof VCustomInventory) {
            return VInventoryView.class;
        }
        if (top instanceof AnvilInventory) {
            return Anvil.class;
        }
        if (top instanceof EnchantingInventory) {
            return Enchanting.class;
        }
        return top instanceof MerchantInventory ? Merchants.class : VInventoryView.class;
    }

    /** The raw slot of a menu's result (Bukkit's {@code SlotType.RESULT}); -1 for none. */
    static int resultSlot(InventoryType type) {
        return switch (type) {
            case CRAFTING, WORKBENCH -> 0;
            case STONECUTTER -> 1;
            case FURNACE, SMOKER, BLAST_FURNACE, ANVIL, GRINDSTONE, CARTOGRAPHY, MERCHANT -> 2;
            case SMITHING, LOOM -> 3;
            default -> -1;
        };
    }

    /** An anvil's view: the repair cost and the new name of its last {@code PrepareAnvilEvent}. */
    public abstract static class Anvil extends VInventoryView implements AnvilView {
        int repairCost;
        int itemCost;
        int maximumCost = 40;
        boolean bypass;
        String renameText = "";

        protected Anvil(VPlayer player, VInventory top, Component title) {
            super(player, top, title);
        }

        @Override
        public AnvilInventory getTopInventory() {
            return (AnvilInventory) top;
        }

        @Override
        public String getRenameText() {
            return renameText;
        }

        @Override
        public int getRepairItemCountCost() {
            return itemCost;
        }

        @Override
        public int getRepairCost() {
            return repairCost;
        }

        @Override
        public int getMaximumRepairCost() {
            return maximumCost;
        }

        @Override
        public void setRepairItemCountCost(int amount) {
            itemCost = amount;
        }

        @Override
        public void setRepairCost(int cost) {
            repairCost = cost;
        }

        @Override
        public void setMaximumRepairCost(int cost) {
            if (cost < 0) {
                throw new IllegalArgumentException("Maximum repair cost must be positive (or 0)");
            }
            maximumCost = cost;
        }

        @Override
        public boolean bypassesEnchantmentLevelRestriction() {
            return bypass;
        }

        @Override
        public void bypassEnchantmentLevelRestriction(boolean on) {
            bypass = on;
        }
    }

    /** An enchanting table's view: the offers of its last {@code PrepareItemEnchantEvent}. */
    public abstract static class Enchanting extends VInventoryView implements EnchantmentView {
        EnchantmentOffer[] offers = new EnchantmentOffer[3];
        int seed;

        protected Enchanting(VPlayer player, VInventory top, Component title) {
            super(player, top, title);
        }

        @Override
        public EnchantingInventory getTopInventory() {
            return (EnchantingInventory) top;
        }

        @Override
        public int getEnchantmentSeed() {
            return seed;
        }

        @Override
        public void setEnchantmentSeed(int seed) {
            this.seed = seed;
        }

        @Override
        public EnchantmentOffer[] getOffers() {
            return offers;
        }

        /** As Paper: the three offers are replaced in place (the event's array is the view's). */
        @Override
        public void setOffers(EnchantmentOffer[] offers) {
            if (offers.length != 3) {
                throw new IllegalArgumentException("There must be 3 offers given");
            }
            System.arraycopy(offers, 0, this.offers, 0, 3);
        }
    }

    /** A merchant's view: the villager (or the plugin's merchant) its trade events name. */
    public abstract static class Merchants extends VInventoryView implements MerchantView {
        Merchant merchant;

        protected Merchants(VPlayer player, VInventory top, Component title) {
            super(player, top, title);
        }

        @Override
        public MerchantInventory getTopInventory() {
            return (MerchantInventory) top;
        }

        @Override
        public Merchant getMerchant() {
            return merchant;
        }
    }

    /**
     * The crafting grid of a {@code PrepareItemCraftEvent}: the result is the event's (the menu's
     * result slot is about to be computed), the recipe the one the grid makes; the grid reads the
     * menu.
     */
    public abstract static class PreparedCrafting extends VMenuInventory implements InventorySlots.Crafting {
        Recipe recipe;
        ItemStack result;

        protected PreparedCrafting(VPlayer player, String menuType) {
            super(player, menuType);
        }

        @Override
        VItemStack slot(int index) {
            if (index == 0) {
                return result == null || result.isEmpty() ? null : VItemStack.of(result);
            }
            return super.slot(index);
        }

        @Override
        void put(int index, VItemStack stack) {
            if (index == 0) {
                result = stack;
            } else {
                super.put(index, stack);
            }
        }

        @Override
        public Recipe getRecipe() {
            return recipe;
        }
    }
}
