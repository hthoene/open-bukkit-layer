// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import io.papermc.paper.event.world.StructuresLocateEvent;
import io.papermc.paper.math.Position;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.StructureSearchResult;

/**
 * The structure search queries of the scenario probe: a {@code StructuresLocateEvent} listener
 * that records the searches and, as {@code locate_mode} sets it, lets them run ({@code pass}),
 * cancels them ({@code cancel}), gives the result itself ({@code result}: a stronghold at
 * 100 64 -200) or narrows the search ({@code narrow}: radius 1, only mineshafts); and a search
 * through {@code World.locateNearestStructure} ({@code locate}).
 */
final class LocateProbe implements Listener {
    private static volatile String mode = "pass";
    private static final List<Object> SEEN = new ArrayList<>();

    @EventHandler
    public void onLocate(StructuresLocateEvent event) {
        Map<String, Object> seen = new LinkedHashMap<>();
        seen.put("world", event.getWorld().getName());
        Location o = event.getOrigin();
        seen.put("origin", List.of(o.getBlockX(), o.getBlockY(), o.getBlockZ()));
        List<Object> structures = new ArrayList<>();
        for (Structure s : event.getStructures()) {
            structures.add(s.getKey().toString());
        }
        structures.sort(null);
        seen.put("structures", structures);
        seen.put("radius", event.getRadius());
        seen.put("unexplored", event.shouldFindUnexplored());
        synchronized (SEEN) {
            SEEN.add(seen);
        }
        switch (mode) {
            case "cancel" -> event.setCancelled(true);
            case "result" ->
                event.setResult(new StructuresLocateEvent.Result(Position.block(100, 64, -200), Structure.STRONGHOLD));
            case "narrow" -> {
                event.setRadius(1);
                event.setStructures(List.of(Structure.MINESHAFT));
            }
            default -> {}
        }
    }

    /** {@code locate_mode <mode>}: the mode; the searches seen so far are forgotten. */
    static Object mode(String[] a) {
        mode = a[0];
        synchronized (SEEN) {
            SEEN.clear();
        }
        return mode;
    }

    /** {@code locate_seen}: the searches seen since the mode was set. */
    static Object seen() {
        synchronized (SEEN) {
            return List.copyOf(SEEN);
        }
    }

    /** {@code locate <world> <x y z> <structure> <radius> <unexplored>}. */
    static Object locate(String[] a) {
        World w = Bukkit.getWorld(a[0]);
        Structure structure = Registry.STRUCTURE.get(NamespacedKey.fromString(a[4]));
        if (w == null || structure == null) {
            return Map.of("error", "unknown world or structure");
        }
        Location origin = new Location(w, Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
        StructureSearchResult r =
                w.locateNearestStructure(origin, structure, Integer.parseInt(a[5]), Boolean.parseBoolean(a[6]));
        if (r == null) {
            return "none";
        }
        Location l = r.getLocation();
        return List.of(r.getStructure().getKey().toString(), l.getBlockX(), l.getBlockZ());
    }
}
