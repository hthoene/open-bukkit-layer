// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.behave;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;

/**
 * The items that appeared far below the platforms of the scenarios (y 200): kelp from the sea, drops of the world's own
 * mobs. They come at random. An item of a scenario that falls down there appeared above and is none of them.
 */
final class ForeignItems implements Listener {
    private static final int BELOW = 150;

    private final Set<UUID> items = new HashSet<>();

    boolean has(Item item) {
        return items.contains(item.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    void on(ItemSpawnEvent e) {
        if (e.getLocation().getY() < BELOW) items.add(e.getEntity().getUniqueId());
    }
}
