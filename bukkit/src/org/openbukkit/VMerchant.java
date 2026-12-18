// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.openbukkit.abi.SoulInventories;
import org.openbukkit.jvm.Native;

/**
 * A plugin's merchant ({@code Server.createMerchant}): its offers live here; while a player
 * trades with it, the server's merchant menu runs the trades over a copy and counts their uses,
 * which flow back into these offers when they are read.
 */
final class VMerchant implements Merchant {
    final Component title;
    private final List<MerchantRecipe> recipes = new ArrayList<>();
    /** The player trading now, null for none. */
    volatile VPlayer trader;

    private boolean unavailable;

    VMerchant(Component title) {
        this.title = title;
    }

    /** Build the view without taking the merchant's current trading session. */
    static InventoryView view(VPlayer player, Merchant merchant, Component title) {
        if (merchant instanceof org.bukkit.entity.AbstractVillager villager) {
            VMenuInventory inventory = VMenuInventory.create(player, "minecraft:merchant");
            inventory.trader = villager;
            VInventoryView view = VInventoryView.create(player, inventory, title == null ? villager.name() : title);
            if (view instanceof VMenuViews.Merchants m) m.merchant = villager;
            return view;
        }
        if (merchant != null && !(merchant instanceof VMerchant)) {
            throw new UnsupportedOperationException(
                    "Open Bukkit Layer: opening the trades of a villager or wandering trader for a player");
        }
        VMerchant m = merchant != null ? (VMerchant) merchant : new VMerchant(title);
        VMenuInventory inv = VMenuInventory.create(player, "minecraft:merchant");
        inv.merchant = m;
        // Without a title, a plugin's merchant is named as a villager (as on Paper).
        Component t =
                title != null ? title : m.title != null ? m.title : Component.translatable("entity.minecraft.villager");
        InventoryView view = VInventoryView.create(player, inv, t);
        if (view instanceof VMenuViews.Merchants v) {
            v.merchant = m;
        }
        return view;
    }

    /** The offers as the server's merchant menu takes them. */
    synchronized String offersSnbt() {
        refresh();
        StringBuilder b = new StringBuilder("[");
        for (MerchantRecipe r : recipes) {
            String one = TradeEvents.snbt(r);
            if (one.isEmpty()) throw new IllegalArgumentException("Invalid merchant recipe");
            if (b.length() > 1) b.append(',');
            b.append(one);
        }
        return b.append(']').toString();
    }

    private VPlayer activeTrader() {
        VPlayer p = trader;
        if (p != null
                && (!p.isOnline()
                        || p.openView == null
                        || !(p.openView.top instanceof VMenuInventory m)
                        || m.merchant != this)) throw new IllegalStateException("Merchant session unavailable");
        return p;
    }

    synchronized void refresh() {
        VPlayer p = activeTrader();
        if (p == null) {
            if (unavailable) throw new IllegalStateException("Final merchant uses unavailable");
            return;
        }
        int[] counted = NativeBatch.offerUses(NativeBatch.Holder.menu(p.getUniqueId()));
        if (counted == null) {
            var s = Native.scratch();
            int[] status = new int[1];
            String text = Native.readString(
                    buf -> status[0] = SoulInventories.menu_offers(Ctx.current(), s.uuid(p.getUniqueId()), buf));
            Ctx.check(status[0], "Merchant.getRecipes");
            if (!(Snbt.parse(text) instanceof List<?> offers))
                throw new IllegalStateException("Missing merchant offers");
            counted = new int[offers.size()];
            for (int i = 0; i < offers.size(); i++) {
                if (!(offers.get(i) instanceof Map<?, ?> o) || !(o.get("uses") instanceof Number uses)) {
                    throw new IllegalStateException("Missing merchant uses");
                }
                counted[i] = uses.intValue();
            }
        }
        if (counted.length != recipes.size()) throw new IllegalStateException("Merchant offers changed");
        for (int i = 0; i < counted.length; i++) recipes.get(i).setUses(counted[i]);
        unavailable = false;
    }

    synchronized void closed(boolean refreshed) {
        try {
            if (!refreshed) refresh();
        } catch (IllegalStateException | UnsupportedOperationException e) {
            unavailable = true;
        } finally {
            trader = null;
        }
    }

    /** The recipes as the plugin last set or changed them, without reading the menu's uses back. */
    synchronized List<MerchantRecipe> current() {
        return List.copyOf(recipes);
    }

    @Override
    public synchronized List<MerchantRecipe> getRecipes() {
        refresh();
        return List.copyOf(recipes);
    }

    @Override
    public synchronized void setRecipes(List<MerchantRecipe> recipes) {
        var copy = List.copyOf(recipes);
        VPlayer p = activeTrader();
        if (p != null) {
            Ctx.check(NativeBatch.setOffers(NativeBatch.Holder.menu(p.getUniqueId()), copy), "Merchant.setRecipes");
        }
        this.recipes.clear();
        this.recipes.addAll(copy);
        unavailable = false;
    }

    @Override
    public synchronized MerchantRecipe getRecipe(int i) {
        refresh();
        return recipes.get(i);
    }

    @Override
    public synchronized void setRecipe(int i, MerchantRecipe recipe) {
        List<MerchantRecipe> copy = new ArrayList<>(getRecipes());
        copy.set(i, recipe);
        setRecipes(copy);
    }

    @Override
    public synchronized int getRecipeCount() {
        refresh();
        return recipes.size();
    }

    @Override
    public boolean isTrading() {
        return getTrader() != null;
    }

    @Override
    public HumanEntity getTrader() {
        VPlayer p = trader;
        return p != null
                        && p.isOnline()
                        && p.openView != null
                        && p.openView.top instanceof VMenuInventory m
                        && m.merchant == this
                ? p
                : null;
    }
}
