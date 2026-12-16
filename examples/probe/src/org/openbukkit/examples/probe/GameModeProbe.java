// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.inventory.ItemStack;

final class GameModeProbe implements Listener {
    private final List<Object> changes = new ArrayList<>();
    private Location position;
    private boolean cancel;
    private volatile List<Object> result = List.of();

    void start(ProbePlugin plugin, Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.setLevel(7);
            player.setFoodLevel(13);
            player.getInventory().setItem(7, new ItemStack(Material.APPLE, 3));
            position = player.getLocation();
            Bukkit.getPluginManager().registerEvents(this, plugin);
            try {
                change(player, GameMode.SURVIVAL);
                change(player, GameMode.CREATIVE);
                cancel = true;
                change(player, GameMode.SURVIVAL);
                result = List.copyOf(changes);
            } finally {
                HandlerList.unregisterAll(this);
            }
        });
    }

    private void change(Player player, GameMode mode) {
        player.setGameMode(mode);
        changes.add(player.getGameMode());
    }

    @EventHandler
    public void onChange(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItem(7);
        changes.add(List.of(
                player.getGameMode(),
                event.getNewGameMode(),
                event.getCause(),
                position.equals(player.getLocation()),
                player.getLevel(),
                player.getFoodLevel(),
                item.getType(),
                item.getAmount()));
        event.setCancelled(cancel);
    }

    List<Object> result() {
        return result;
    }
}
