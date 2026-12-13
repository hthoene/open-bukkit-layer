// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The arrow pickup queries of the scenario probe: a {@code PlayerPickupArrowEvent} listener that
 * records the pickups (each different one once: the server offers a cancelled pickup again every
 * tick) and, as {@code arrows_mode} sets it, lets them happen ({@code pass}) or cancels them
 * ({@code cancel}); {@code arrows_seen} answers what it recorded.
 */
final class ArrowProbe implements Listener {
    private static volatile boolean cancel;
    private static final Set<Map<String, Object>> SEEN = new LinkedHashSet<>();

    @EventHandler
    public void onPickup(PlayerPickupArrowEvent event) {
        Map<String, Object> seen = new LinkedHashMap<>();
        seen.put("player", event.getPlayer().getName());
        seen.put("arrow", event.getArrow().getType().getKey().toString());
        ItemStack stack = event.getItem().getItemStack();
        seen.put("item", stack.getType().getKey() + " x" + stack.getAmount());
        seen.put("remaining", event.getRemaining());
        synchronized (SEEN) {
            SEEN.add(seen);
        }
        if (cancel) {
            event.setCancelled(true);
        }
    }

    /** {@code arrows_mode <pass|cancel>}: the mode; the pickups seen so far are forgotten. */
    static Object mode(String[] a) {
        cancel = a[0].equals("cancel");
        synchronized (SEEN) {
            SEEN.clear();
        }
        return a[0];
    }

    /** {@code arrows_seen}: the pickups seen since the mode was set. */
    static Object seen() {
        synchronized (SEEN) {
            return new ArrayList<>(SEEN);
        }
    }
}
