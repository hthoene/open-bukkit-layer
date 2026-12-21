// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * A player's persistent data (values of several types set, and read back as text) with the state
 * data sync plugins carry besides it: level, effects, ender chest, maximum health.
 */
final class PlayerDataProbe {
    private static final NamespacedKey TEXT = new NamespacedKey("probe", "text");
    private static final NamespacedKey NUMBER = new NamespacedKey("probe", "number");
    private static final NamespacedKey LONGS = new NamespacedKey("probe", "longs");
    private static final NamespacedKey NESTED = new NamespacedKey("probe", "nested");
    private static final NamespacedKey NAMES = new NamespacedKey("probe", "names");

    private PlayerDataProbe() {}

    /** {@code player_data_set <name>} sets the values, {@code player_data <name>} reads them. */
    static Object query(String kind, String[] a) {
        Player player = Bukkit.getPlayerExact(a[0]);
        return kind.equals("player_data_set") ? set(player) : read(player);
    }

    private static Object set(Player player) {
        if (player == null) {
            return null;
        }
        PersistentDataContainer data = player.getPersistentDataContainer();
        data.set(TEXT, PersistentDataType.STRING, "kept \"quoted\" text");
        data.set(NUMBER, PersistentDataType.INTEGER, 42);
        data.set(LONGS, PersistentDataType.LONG_ARRAY, new long[] {1L, -2L, Long.MAX_VALUE});
        PersistentDataContainer nested = data.getAdapterContext().newPersistentDataContainer();
        nested.set(NUMBER, PersistentDataType.DOUBLE, 1.5);
        nested.set(TEXT, PersistentDataType.STRING, "inner");
        data.set(NESTED, PersistentDataType.TAG_CONTAINER, nested);
        data.set(NAMES, PersistentDataType.LIST.strings(), List.of("a", "b"));
        return read(player);
    }

    private static Object read(Player player) {
        if (player == null) {
            return null;
        }
        PersistentDataContainer data = player.getPersistentDataContainer();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(
                "keys",
                data.getKeys().stream().map(NamespacedKey::toString).sorted().toList());
        out.put("text", data.get(TEXT, PersistentDataType.STRING));
        out.put("number", data.get(NUMBER, PersistentDataType.INTEGER));
        long[] longs = data.get(LONGS, PersistentDataType.LONG_ARRAY);
        out.put("longs", longs == null ? null : Arrays.toString(longs));
        PersistentDataContainer nested = data.get(NESTED, PersistentDataType.TAG_CONTAINER);
        out.put(
                "nested",
                nested == null
                        ? null
                        : nested.get(NUMBER, PersistentDataType.DOUBLE) + " "
                                + nested.get(TEXT, PersistentDataType.STRING));
        out.put("names", data.get(NAMES, PersistentDataType.LIST.strings()));
        out.put("level", player.getLevel());
        out.put(
                "effects",
                player.getActivePotionEffects().stream()
                        .map(e -> e.getType().getKey() + " " + e.getAmplifier())
                        .sorted()
                        .toList());
        ItemStack ender = player.getEnderChest().getItem(0);
        out.put("ender", ender == null ? null : ender.getType().getKey() + " " + ender.getAmount());
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        out.put("max_health", max == null ? null : max.getBaseValue());
        return out;
    }
}
