// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;

/**
 * Compatibility name of a merchant menu's inventory (NMS mode): the two payment slots and the
 * result. Plugins test for it to find the trade slots of a player's open menu and build the
 * inventories of their own merchant menus with it (InventoryFramework); the layer's own menus are
 * not Mojang's, so none of them is one.
 */
public class CraftInventoryMerchant extends CraftInventory implements MerchantInventory {
    private final net.minecraft.world.item.trading.Merchant merchant;

    public CraftInventoryMerchant(net.minecraft.world.inventory.MerchantContainer inventory) {
        this(null, inventory);
    }

    public CraftInventoryMerchant(
            net.minecraft.world.item.trading.Merchant merchant,
            net.minecraft.world.inventory.MerchantContainer inventory) {
        super(inventory);
        this.merchant = merchant;
    }

    @Override
    public net.minecraft.world.inventory.MerchantContainer getInventory() {
        return (net.minecraft.world.inventory.MerchantContainer) container;
    }

    @Override
    public InventoryType getType() {
        return InventoryType.MERCHANT;
    }

    private static final java.lang.reflect.Field SELECTION_HINT = field("selectionHint");
    private static final java.lang.reflect.Field MERCHANT = field("merchant");

    private static java.lang.reflect.Field field(String name) {
        try {
            var f = net.minecraft.world.inventory.MerchantContainer.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Object read(java.lang.reflect.Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public int getSelectedRecipeIndex() {
        return (int) read(SELECTION_HINT, getInventory());
    }

    @Override
    public MerchantRecipe getSelectedRecipe() {
        net.minecraft.world.item.trading.MerchantOffer offer = getInventory().getActiveOffer();
        return offer == null ? null : new CraftMerchantRecipe(offer);
    }

    @Override
    public org.bukkit.inventory.Merchant getMerchant() {
        return bukkit(
                merchant != null
                        ? merchant
                        : (net.minecraft.world.item.trading.Merchant) read(MERCHANT, getInventory()));
    }

    /**
     * Bukkit's merchant of one of Mojang's: a villager's entity, else the merchant's trades
     * themselves (a plugin's merchant, Paper's {@code CraftMerchantCustom}).
     */
    public static org.bukkit.inventory.Merchant bukkit(net.minecraft.world.item.trading.Merchant merchant) {
        if (merchant == null) {
            return null;
        }
        if (merchant instanceof net.minecraft.world.entity.Entity entity
                && org.bukkit.Bukkit.getEntity(entity.getUUID()) instanceof org.bukkit.inventory.Merchant own) {
            return own;
        }
        return new Trades(merchant);
    }

    /** A Mojang merchant's trades as a Bukkit merchant: reads and writes its offers. */
    private record Trades(net.minecraft.world.item.trading.Merchant merchant) implements org.bukkit.inventory.Merchant {
        @Override
        public List<MerchantRecipe> getRecipes() {
            List<MerchantRecipe> out = new ArrayList<>();
            for (net.minecraft.world.item.trading.MerchantOffer offer : merchant.getOffers()) {
                out.add(new CraftMerchantRecipe(offer));
            }
            return java.util.Collections.unmodifiableList(out);
        }

        @Override
        public void setRecipes(List<MerchantRecipe> recipes) {
            net.minecraft.world.item.trading.MerchantOffers offers =
                    new net.minecraft.world.item.trading.MerchantOffers();
            for (MerchantRecipe recipe : recipes) {
                offers.add(CraftMerchantRecipe.fromBukkit(recipe).toMinecraft());
            }
            merchant.overrideOffers(offers);
        }

        @Override
        public MerchantRecipe getRecipe(int i) {
            return new CraftMerchantRecipe(merchant.getOffers().get(i));
        }

        @Override
        public void setRecipe(int i, MerchantRecipe recipe) {
            merchant.getOffers().set(i, CraftMerchantRecipe.fromBukkit(recipe).toMinecraft());
        }

        @Override
        public int getRecipeCount() {
            return merchant.getOffers().size();
        }

        @Override
        public boolean isTrading() {
            return merchant.getTradingPlayer() != null;
        }

        @Override
        public org.bukkit.entity.HumanEntity getTrader() {
            net.minecraft.world.entity.player.Player trader = merchant.getTradingPlayer();
            return trader == null
                            || !(org.bukkit.Bukkit.getEntity(trader.getUUID())
                                    instanceof org.bukkit.entity.HumanEntity h)
                    ? null
                    : h;
        }
    }
}
