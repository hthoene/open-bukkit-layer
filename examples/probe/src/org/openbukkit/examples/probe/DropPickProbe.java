// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import io.papermc.paper.event.player.PlayerPickBlockEvent;
import io.papermc.paper.event.player.PlayerPickEntityEvent;
import io.papermc.paper.event.player.PlayerPickItemEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDropItemEvent;

/**
 * The drop and pick queries of the scenario probe: an {@code EntityDropItemEvent} listener that
 * records each different drop once (dropper type, item type) and, as {@code drops_mode} sets it,
 * lets them happen ({@code pass}) or cancels them ({@code cancel}); a {@code PlayerPickItemEvent}
 * listener that records the picks of blocks and entities (block or entity, item, slots) and lets them happen ({@code pass}),
 * cancels them ({@code cancel}) or moves them to the last hotbar slot ({@code slot}). Queries
 * {@code drops_mode}, {@code drops_seen}, {@code picks_mode}, {@code picks_seen}, {@code held
 * <name>} (the selected hotbar slot) and {@code item_types <world> <x y z> <radius>} (the item
 * types of the item entities near, each once).
 */
final class DropPickProbe implements Listener {
    private static volatile String drops = "pass";
    private static volatile String picks = "pass";
    private static final Set<Map<String, Object>> DROPS = new LinkedHashSet<>();
    private static final List<Map<String, Object>> PICKS = new ArrayList<>();

    @EventHandler
    public void onDrop(EntityDropItemEvent event) {
        Map<String, Object> seen = new LinkedHashMap<>();
        seen.put("entity", event.getEntity().getType().getKey().toString());
        seen.put("item", event.getItemDrop().getItemStack().getType().getKey().toString());
        synchronized (DROPS) {
            DROPS.add(seen);
        }
        if (drops.equals("cancel")) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPick(PlayerPickItemEvent event) {
        Map<String, Object> seen = new LinkedHashMap<>();
        seen.put("player", event.getPlayer().getName());
        if (event instanceof PlayerPickBlockEvent block) {
            seen.put("block", block.getBlock().getType().getKey().toString());
        } else if (event instanceof PlayerPickEntityEvent entity) {
            seen.put("entity", entity.getEntity().getType().getKey().toString());
        }
        seen.put(
                "item",
                event.getItem().getType().getKey() + " x" + event.getItem().getAmount());
        seen.put("target", event.getTargetSlot());
        seen.put("source", event.getSourceSlot());
        synchronized (PICKS) {
            PICKS.add(seen);
        }
        switch (picks) {
            case "cancel" -> event.setCancelled(true);
            case "slot" -> event.setTargetSlot(8);
            default -> {}
        }
    }

    /** {@code drops_mode <pass|cancel>}: the mode; the drops seen so far are forgotten. */
    static Object dropsMode(String[] a) {
        drops = a[0];
        synchronized (DROPS) {
            DROPS.clear();
        }
        return a[0];
    }

    /** {@code drops_seen}: the drops seen since the mode was set. */
    static Object dropsSeen() {
        synchronized (DROPS) {
            return new ArrayList<>(DROPS);
        }
    }

    /** {@code picks_mode <pass|cancel|slot>}: the mode; the picks seen so far are forgotten. */
    static Object picksMode(String[] a) {
        picks = a[0];
        synchronized (PICKS) {
            PICKS.clear();
        }
        return a[0];
    }

    /** {@code picks_seen}: the picks seen since the mode was set. */
    static Object picksSeen() {
        synchronized (PICKS) {
            return new ArrayList<>(PICKS);
        }
    }

    /** {@code held <name>}: the player's selected hotbar slot. */
    static Object held(String[] a) {
        Player p = Bukkit.getPlayerExact(a[0]);
        return p == null ? null : p.getInventory().getHeldItemSlot();
    }

    /** {@code item_types <world> <x y z> <radius>}: the item types of the item entities near. */
    static Object itemTypes(String[] a) {
        World w = Bukkit.getWorld(a[0]);
        if (w == null) {
            return null;
        }
        Location at = new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]));
        double r = Double.parseDouble(a[4]);
        Set<String> types = new TreeSet<>();
        for (Entity e : w.getNearbyEntities(at, r, r, r)) {
            if (e instanceof Item item) {
                types.add(item.getItemStack().getType().getKey().toString());
            }
        }
        return new ArrayList<>(types);
    }
}
