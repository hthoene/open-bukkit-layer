// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.inventory.view;

import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.inventory.CraftInventoryView;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.HumanEntity;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.view.EnchantmentView;

/**
 * Compatibility name of the Bukkit view of one of Mojang's enchanting menus that a plugin runs
 * (NMS mode): plugins make the views of their own enchanting menus with it (InventoryFramework).
 * The offers are the menu's three costs and clues (an enchantment's registry id, -1 for none).
 * The layer's own enchanting tables are the server's menus, not Mojang's: their views are not one.
 */
public class CraftEnchantmentView extends CraftInventoryView implements EnchantmentView {
    private static final java.lang.reflect.Field SEED;

    static {
        try {
            SEED = net.minecraft.world.inventory.EnchantmentMenu.class.getDeclaredField("enchantmentSeed");
            SEED.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public CraftEnchantmentView(
            HumanEntity player, EnchantingInventory viewing, net.minecraft.world.inventory.EnchantmentMenu container) {
        super(player, viewing, container);
    }

    private net.minecraft.world.inventory.EnchantmentMenu enchanting() {
        return (net.minecraft.world.inventory.EnchantmentMenu) getHandle();
    }

    @Override
    public EnchantingInventory getTopInventory() {
        return (EnchantingInventory) super.getTopInventory();
    }

    @Override
    public int getEnchantmentSeed() {
        return enchanting().getEnchantmentSeed();
    }

    @Override
    public void setEnchantmentSeed(int seed) {
        try {
            ((net.minecraft.world.inventory.DataSlot) SEED.get(enchanting())).set(seed);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static net.minecraft.core.IdMap<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>>
            ids() {
        return org.openbukkit.nms.Nms.registries()
                .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .asHolderIdMap();
    }

    @Override
    public EnchantmentOffer[] getOffers() {
        var menu = enchanting();
        var ids = ids();
        EnchantmentOffer[] offers = new EnchantmentOffer[3];
        for (int i = 0; i < 3; i++) {
            var holder = menu.enchantClue[i] < 0 ? null : ids.byId(menu.enchantClue[i]);
            NamespacedKey key = holder == null
                    ? null
                    : holder.unwrapKey()
                            .map(k -> NamespacedKey.fromString(k.identifier().toString()))
                            .orElse(null);
            Enchantment enchantment = key == null ? null : org.bukkit.Registry.ENCHANTMENT.get(key);
            offers[i] =
                    enchantment == null ? null : new EnchantmentOffer(enchantment, menu.levelClue[i], menu.costs[i]);
        }
        return offers;
    }

    @Override
    public void setOffers(EnchantmentOffer[] offers) {
        if (offers.length != 3) {
            throw new IllegalArgumentException("There must be 3 offers given");
        }
        var menu = enchanting();
        var ids = ids();
        var registry =
                org.openbukkit.nms.Nms.registries().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        for (int i = 0; i < 3; i++) {
            EnchantmentOffer offer = offers[i];
            if (offer == null) {
                menu.enchantClue[i] = -1;
                menu.levelClue[i] = -1;
                menu.costs[i] = 0;
                continue;
            }
            var holder = registry.get(net.minecraft.resources.Identifier.parse(
                            offer.getEnchantment().getKey().toString()))
                    .orElseThrow(() -> new IllegalArgumentException("Unknown enchantment " + offer.getEnchantment()));
            menu.enchantClue[i] = ids.getId(holder);
            menu.levelClue[i] = offer.getEnchantmentLevel();
            menu.costs[i] = offer.getCost();
        }
    }
}
