// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;

/**
 * The vehicle queries of the scenario probe: records, in order, the {@code VehicleCreateEvent},
 * the {@code EntityPlaceEvent} and the {@code EntitySpawnEvent} of boats and minecarts and, as
 * {@code vehicles_mode} sets it, lets the create event happen ({@code pass}) or cancels it
 * ({@code cancel}); {@code vehicles_seen} answers what it recorded, {@code vehicles_spawn <world>
 * <x y z> <type>} spawns one as a plugin does ({@code World.spawnEntity}).
 */
final class VehicleProbe implements Listener {
    private static volatile boolean cancel;
    private static final List<String> SEEN = new ArrayList<>();

    private static void record(String what) {
        synchronized (SEEN) {
            SEEN.add(what);
        }
    }

    @EventHandler
    public void onCreate(VehicleCreateEvent event) {
        record("create " + event.getVehicle().getType().getKey());
        if (cancel) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlace(EntityPlaceEvent event) {
        record("place " + event.getEntity().getType().getKey()
                + (event.getPlayer() == null ? "" : " by " + event.getPlayer().getName()));
    }

    @EventHandler
    public void onSpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof Vehicle v) {
            record("spawn " + v.getType().getKey());
        }
    }

    /** {@code vehicles_mode <pass|cancel>}: the mode; the events seen so far are forgotten. */
    static Object mode(String[] a) {
        cancel = a[0].equals("cancel");
        synchronized (SEEN) {
            SEEN.clear();
        }
        return a[0];
    }

    /** {@code vehicles_seen}: the events seen since the mode was set. */
    static Object seen() {
        synchronized (SEEN) {
            return new ArrayList<>(SEEN);
        }
    }

    /** {@code vehicles_spawn <world> <x y z> <type>}: whether the plugin's spawn stayed valid. */
    static Object spawn(String[] a) {
        World w = Bukkit.getWorld(a[0]);
        if (w == null) {
            return null;
        }
        Location at = new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]));
        return w.spawnEntity(at, EntityType.valueOf(a[4])).isValid();
    }
}
