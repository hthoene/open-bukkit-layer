// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.RenderType;

/**
 * A scoreboard criterion by name ({@code Server.getScoreboardCriteria}), one instance per name:
 * Vanilla's read-only criteria (set by the game, not by commands) and its render types.
 */
record VCriteria(String getName) implements Criteria {
    /** Vanilla's criteria that only the game sets. */
    private static final Set<String> READ_ONLY = Set.of("health", "food", "air", "armor", "xp", "level");
    private static final Map<String, VCriteria> BY_NAME = new ConcurrentHashMap<>();

    static Criteria of(String name) {
        if (name == null) {
            throw new IllegalArgumentException("Criteria name cannot be null");
        }
        return BY_NAME.computeIfAbsent(name, VCriteria::new);
    }

    @Override
    public boolean isReadOnly() {
        return READ_ONLY.contains(getName);
    }

    @Override
    public RenderType getDefaultRenderType() {
        return getName.equals("health") ? RenderType.HEARTS : RenderType.INTEGER;
    }
}
