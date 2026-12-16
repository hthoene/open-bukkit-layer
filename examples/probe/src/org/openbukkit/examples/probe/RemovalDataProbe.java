// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Pig;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.persistence.PersistentDataType;

final class RemovalDataProbe implements Listener {
    private static final NamespacedKey KEY = new NamespacedKey("probe", "origin");
    private final List<String> removals = new ArrayList<>();
    private UUID target;

    List<String> run(ProbePlugin plugin, Location at) {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        try {
            var pig = at.getWorld().spawn(at, Pig.class);
            target = pig.getUniqueId();
            pig.remove();
            var display = at.getWorld().spawn(at, ItemDisplay.class);
            target = display.getUniqueId();
            display.remove();
            return removals;
        } finally {
            HandlerList.unregisterAll(this);
        }
    }

    @EventHandler
    public void spawn(CreatureSpawnEvent event) {
        if (event.getEntity() instanceof Pig) {
            event.getEntity().getPersistentDataContainer().set(KEY, PersistentDataType.BYTE, (byte) 42);
        }
    }

    @EventHandler
    public void remove(EntityRemoveEvent event) {
        if (!event.getEntity().getUniqueId().equals(target)) return;
        var data = event.getEntity().getPersistentDataContainer();
        removals.add(event.getCause() + "/" + data.getKeys().contains(KEY) + "/"
                + data.has(KEY, PersistentDataType.BYTE) + "/" + data.get(KEY, PersistentDataType.BYTE));
    }
}
