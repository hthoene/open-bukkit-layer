// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.scoreboard;

import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.scoreboard.Criteria;

/**
 * Compatibility name of the scoreboard criteria: {@link #DEFAULTS} are Vanilla's criteria that
 * are not statistics, by name (SkBee lists them through it).
 */
public final class CraftCriteria {
    private CraftCriteria() {}

    public static final Map<String, Criteria> DEFAULTS = defaults();

    private static Map<String, Criteria> defaults() {
        java.util.TreeMap<String, Criteria> map = new java.util.TreeMap<>();
        for (String name : new String[] {
            "dummy",
            "trigger",
            "deathCount",
            "playerKillCount",
            "totalKillCount",
            "health",
            "xp",
            "level",
            "food",
            "air",
            "armor"
        }) {
            map.put(name, Bukkit.getScoreboardCriteria(name));
        }
        return java.util.Collections.unmodifiableMap(map);
    }
}
