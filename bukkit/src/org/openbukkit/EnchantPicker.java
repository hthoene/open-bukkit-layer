// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

/**
 * Vanilla's enchanting-table selection ({@code EnchantmentHelper.selectEnchantment}) over a
 * given set of enchantments, read from their registry data (costs, weights, items, exclusive
 * sets) and drawing from the caller's random.
 */
final class EnchantPicker {
    private EnchantPicker() {}

    static List<Map.Entry<Enchantment, Integer>> select(
            ItemStack stack, int levels, List<Enchantment> pool, Random random) {
        List<Map.Entry<Enchantment, Integer>> out = new ArrayList<>();
        var enchantable = stack.getData(DataComponentTypes.ENCHANTABLE);
        int value = enchantable == null ? 0 : enchantable.value();
        if (value <= 0) {
            return out;
        }
        int level = levels + 1 + random.nextInt(value / 4 + 1) + random.nextInt(value / 4 + 1);
        float f = (random.nextFloat() + random.nextFloat() - 1.0F) * 0.15F;
        level = Math.max(1, Math.round(level + level * f));
        List<Map.Entry<Enchantment, Integer>> available = available(level, stack, pool);
        if (available.isEmpty()) {
            return out;
        }
        var first = pick(available, random);
        if (first == null) {
            return out;
        }
        out.add(first);
        while (random.nextInt(50) <= level) {
            Enchantment last = out.getLast().getKey();
            available.removeIf(
                    e -> e.getKey().equals(last) || e.getKey().conflictsWith(last) || last.conflictsWith(e.getKey()));
            if (available.isEmpty()) {
                break;
            }
            var next = pick(available, random);
            if (next != null) {
                out.add(next);
            }
            level /= 2;
        }
        return out;
    }

    /** Each enchantment for the item with its highest level whose cost range holds {@code level}. */
    private static List<Map.Entry<Enchantment, Integer>> available(int level, ItemStack stack, List<Enchantment> pool) {
        List<Map.Entry<Enchantment, Integer>> out = new ArrayList<>();
        boolean book = stack.getType() == Material.BOOK;
        TypedKey<org.bukkit.inventory.ItemType> item =
                TypedKey.create(RegistryKey.ITEM, stack.getType().getKey());
        for (Enchantment e : pool) {
            var primary = e.getPrimaryItems() != null ? e.getPrimaryItems() : e.getSupportedItems();
            if (!book && !primary.contains(item)) {
                continue;
            }
            for (int l = e.getMaxLevel(); l >= e.getStartLevel(); l--) {
                if (level >= e.getMinModifiedCost(l) && level <= e.getMaxModifiedCost(l)) {
                    out.add(new AbstractMap.SimpleImmutableEntry<>(e, l));
                    break;
                }
            }
        }
        return out;
    }

    /** Vanilla's {@code WeightedRandom.getRandomItem}; null when all weights are 0. */
    private static Map.Entry<Enchantment, Integer> pick(List<Map.Entry<Enchantment, Integer>> list, Random random) {
        int total = 0;
        for (var e : list) {
            total += e.getKey().getWeight();
        }
        if (total <= 0) {
            return null;
        }
        int i = random.nextInt(total);
        for (var e : list) {
            i -= e.getKey().getWeight();
            if (i < 0) {
                return e;
            }
        }
        return null;
    }
}
