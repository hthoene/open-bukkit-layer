// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.HashSet;
import java.util.Set;

/**
 * What the Bukkit plugins say about one entity to one player, as Paper keeps it: while the entity
 * is visible by default the plugins that hide it, else those that show it. A hide is also kept
 * while the entity is hidden by default and nobody shows it: on Paper it says nothing, as only
 * Bukkit plugins change the default and that forgets it; here a native plugin may, and then the
 * entity stays hidden. {@code by} holds the keys of the plugins ({@link VPlayerViews#KEYS}). Null
 * stands for nothing said.
 */
record Sight(boolean shows, Set<Object> by) {
    /** {@code said} with this default: a show ends when the entity is visible by default again. */
    static Sight current(Sight said, boolean byDefault) {
        return said != null && said.shows && byDefault ? null : said;
    }

    /**
     * {@code said} once the plugin hides or shows the entity too. {@code keeps}: the server keeps a
     * hide of what is hidden by default (players 1.33).
     */
    static Sight with(Sight said, Object plugin, boolean hide, boolean byDefault, boolean keeps) {
        if (said != null && said.shows == hide) {
            said = without(said, plugin);
            if (hide ? said != null : byDefault) {
                return said; // others show it still, or it was a hide that ends
            }
            said = null; // the first show outweighs the hides, as on Paper
        }
        if (hide ? !byDefault && !keeps : byDefault) {
            return null; // as by default
        }
        Set<Object> by = said == null ? new HashSet<>() : new HashSet<>(said.by);
        by.add(plugin);
        return new Sight(!hide, Set.copyOf(by));
    }

    /** {@code said} without what the plugin said. */
    private static Sight without(Sight said, Object plugin) {
        if (said == null || !said.by.contains(plugin)) {
            return said;
        }
        Set<Object> by = new HashSet<>(said.by);
        by.remove(plugin);
        return by.isEmpty() ? null : new Sight(said.shows, Set.copyOf(by));
    }

    /** 0: not to see it, 1: to see it, -1: nothing. */
    static int say(Sight said) {
        return said == null ? -1 : said.shows ? 1 : 0;
    }

    /** The server's rule, with what the native plugins say: hidden while one hides, else shown while one shows. */
    static boolean sees(Sight said, boolean byDefault, int others) {
        int mine = say(said);
        return mine != 0 && others != 0 && (byDefault || mine > 0 || others > 0);
    }
}
