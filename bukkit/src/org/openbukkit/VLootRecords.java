// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.Map;

/** Paper's looting and refill records of a lootable container, a block's or an entity's. */
public interface VLootRecords extends com.destroystokyo.paper.loottable.LootableInventory {
    /** A value of the container's data, null without it. */
    Object lootTag(String key);

    void lootTag(String key, Object value);

    /** Soulshale refills no lootable container (Paper's replenishable lootables are off). */
    @Override
    default boolean isRefillEnabled() {
        return false;
    }

    @Override
    default boolean hasBeenFilled() {
        return getLastFilled() != -1;
    }

    /** The plugins' looting and refill records, kept with the container (under a {@code Bukkit.} key). */
    String LOOTABLE = "Bukkit.OpenBukkitLootable";

    @SuppressWarnings("unchecked")
    private Map<String, Object> lootable() {
        return lootTag(LOOTABLE) instanceof Map<?, ?> m
                ? new java.util.LinkedHashMap<>((Map<String, Object>) m)
                : new java.util.LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> looted() {
        return lootable().get("looted") instanceof Map<?, ?> m
                ? new java.util.LinkedHashMap<>((Map<String, Object>) m)
                : new java.util.LinkedHashMap<>();
    }

    private long lootableLong(String key) {
        return lootable().get(key) instanceof Number n ? n.longValue() : -1;
    }

    @Override
    default boolean hasPlayerLooted(java.util.UUID player) {
        return getLastLooted(player) != null;
    }

    /** Paper's default {@code restrict-player-reloot}: a player loots a container once. */
    @Override
    default boolean canPlayerLoot(java.util.UUID player) {
        return getLastLooted(player) == null;
    }

    @Override
    default Long getLastLooted(java.util.UUID player) {
        return looted().get(String.valueOf(player)) instanceof Number n ? n.longValue() : null;
    }

    @Override
    default boolean setHasPlayerLooted(java.util.UUID player, boolean looted) {
        Map<String, Object> players = looted();
        String id = String.valueOf(player);
        boolean before = players.containsKey(id);
        if (looted) {
            players.put(id, System.currentTimeMillis());
        } else {
            players.remove(id);
        }
        Map<String, Object> data = lootable();
        data.put("looted", players);
        lootTag(LOOTABLE, data);
        return before;
    }

    @Override
    default boolean hasPendingRefill() {
        long next = getNextRefill();
        return next != -1 && next > getLastFilled();
    }

    @Override
    default long getLastFilled() {
        return lootableLong("lastFilled");
    }

    @Override
    default long getNextRefill() {
        return lootableLong("nextRefill");
    }

    @Override
    default long setNextRefill(long refillAt) {
        long before = getNextRefill();
        Map<String, Object> data = lootable();
        data.put("nextRefill", refillAt < 0 ? -1L : refillAt);
        lootTag(LOOTABLE, data);
        return before;
    }
}
