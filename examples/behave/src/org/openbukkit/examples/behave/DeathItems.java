// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.behave;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * What plugins do with the items of a death: {@code death amounts} changes the stacks of the drops
 * themselves, {@code death again} takes all drops and gives them back at a later priority,
 * {@code death keep} moves the player's stone to the kept items and adds a note; {@code death count}
 * tells the items in the world and on the player ({@code total}: without their slots).
 */
final class DeathItems implements Listener {
    private static DeathItems active;

    private final String how;
    private List<ItemStack> taken = List.of();

    private DeathItems(String how) {
        this.how = how;
    }

    static List<String> run(String how, Player player, World world) {
        if (how.equals("count") || how.equals("total")) {
            List<String> lines = count(player, world, how.equals("count"));
            lines.forEach(player::sendMessage);
            return lines;
        }
        if (active != null) {
            HandlerList.unregisterAll(active);
            active = null;
        }
        if (!how.equals("off")) {
            active = new DeathItems(how);
            Bukkit.getPluginManager().registerEvents(active, JavaPlugin.getPlugin(BehavePlugin.class));
        }
        return List.of("done");
    }

    private static List<String> count(Player player, World world, boolean slots) {
        Map<Material, Integer> total = new TreeMap<>();
        for (Item item : world.getNearbyEntitiesByType(Item.class, new Location(world, 0.5, Fixture.Y, 0.5), 60)) {
            total.merge(item.getItemStack().getType(), item.getItemStack().getAmount(), Integer::sum);
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack != null && !stack.isEmpty()) {
                total.merge(stack.getType(), stack.getAmount(), Integer::sum);
                if (slots) {
                    out.add("slot " + i + " " + stack.getType() + "x" + stack.getAmount());
                }
            }
        }
        out.add("total " + total);
        out.add("level " + player.getLevel());
        return out;
    }

    @EventHandler(priority = EventPriority.LOW)
    void first(EntityDeathEvent e) {
        List<ItemStack> drops = e.getDrops();
        switch (how) {
            case "amounts" -> {
                for (ItemStack stack : drops) {
                    stack.setAmount(stack.getType() == Material.DIRT ? 0 : 7);
                }
            }
            case "again" -> {
                taken = List.copyOf(drops);
                drops.clear();
            }
            case "keep" -> {
                if (e instanceof PlayerDeathEvent death) {
                    drops.stream()
                            .filter(stack -> stack.getType() == Material.STONE)
                            .forEach(death.getItemsToKeep()::add);
                    drops.removeIf(stack -> stack.getType() == Material.STONE);
                    death.getItemsToKeep().add(new ItemStack(Material.PAPER, 2));
                }
            }
            default -> {}
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    void second(EntityDeathEvent e) {
        if (how.equals("again")) {
            e.getDrops().addAll(taken);
        }
    }
}
