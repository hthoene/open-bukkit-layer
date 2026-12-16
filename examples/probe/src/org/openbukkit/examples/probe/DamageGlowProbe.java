// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Rabbit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;

final class DamageGlowProbe implements Listener {
    private final List<Boolean> states = new ArrayList<>();
    private Rabbit rabbit;
    private ItemDisplay display;

    List<Boolean> run(ProbePlugin plugin, Location at) {
        rabbit = at.getWorld().spawn(at, Rabbit.class);
        try {
            display = at.getWorld().spawn(at, ItemDisplay.class);
            Bukkit.getPluginManager().registerEvents(this, plugin);
            double health = rabbit.getHealth();
            rabbit.damage(1);
            states.add(display.isGlowing());
            states.add(rabbit.getHealth() == health);
            return states;
        } finally {
            HandlerList.unregisterAll(this);
            if (display != null) {
                display.remove();
            }
            rabbit.remove();
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (!event.getEntity().getUniqueId().equals(rabbit.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        states.add(display.isGlowing());
        display.setGlowing(true);
        states.add(display.isGlowing());
        display.setGlowing(false);
        states.add(display.isGlowing());
        display.setGlowing(true);
    }
}
