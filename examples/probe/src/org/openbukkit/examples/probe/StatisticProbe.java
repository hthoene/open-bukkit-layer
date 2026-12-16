// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;

final class StatisticProbe implements Listener {
    private static volatile List<Integer> seen = List.of();

    private static final List<String> actions = new ArrayList<>();

    static final class CoalExperience implements Listener {
        @EventHandler(priority = EventPriority.LOWEST)
        public void onBreak(BlockBreakEvent event) {
            if (event.getBlock().getType() == Material.COAL_ORE) {
                event.setExpToDrop(2);
            }
        }
    }

    static Object coal(Player player) {
        int drops = 0;
        int xp = player.getTotalExperience();
        for (var stack : player.getInventory().all(Material.COAL).values()) {
            drops += stack.getAmount();
        }
        for (var entity : player.getNearbyEntities(8, 8, 8)) {
            if (entity instanceof Item item && item.getItemStack().getType() == Material.COAL) {
                drops += item.getItemStack().getAmount();
            } else if (entity instanceof ExperienceOrb orb) {
                xp += orb.getExperience() * orb.getCount();
            }
        }
        return List.of(drops, xp, player.getStatistic(Statistic.MINE_BLOCK, Material.COAL_ORE));
    }

    static void breakBlock(ProbePlugin plugin, Player player) {
        player.setLevel(11);
        player.setFoodLevel(13);
        player.setHealth(12);
        player.setWalkSpeed(0.25f);
        player.setFlySpeed(0.125f);
        player.setFlying(true);
        player.setViewDistance(5);
        player.setRespawnLocation(new Location(player.getWorld(), 4, 200, 1), true);
        // The per-player view distance takes effect on the next tick.
        plugin.getServer()
                .getScheduler()
                .runTaskLater(
                        plugin,
                        () -> {
                            var block = player.getWorld().getBlockAt(2, 200, 2);
                            block.setType(Material.STONE);
                            actions.add("removed=" + player.breakBlock(block) + "/" + block.getType());
                        },
                        3L);
    }

    private static void record(String event, Player player) {
        Location respawn = player.getRespawnLocation(false);
        actions.add(event + "/" + player.getHealth() + "/" + player.getLevel() + "/" + player.getFoodLevel()
                + "/" + player.getWalkSpeed() + "/" + player.getFlySpeed() + "/" + player.isFlying()
                + "/" + player.getViewDistance() + "/" + (respawn == null ? null : respawn.getBlockX())
                + "/" + player.getCurrentInput().isForward());
        recordRespawn(event, player);
    }

    private static void recordRespawn(String event, Player player) {
        Location validated = player.getRespawnLocation();
        actions.add(event + "/respawn="
                + (validated == null ? null : validated.getX() + "/" + validated.getY() + "/" + validated.getZ()));
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.LEFT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        Material block = event.getClickedBlock().getType();
        if (block == Material.DIRT) {
            recordRespawn("interact", event.getPlayer());
        } else if (block == Material.COAL_ORE) {
            record("interact", event.getPlayer());
        }
    }

    static Object playerResult(Player player) {
        record("after", player);
        return List.copyOf(actions);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Material block = event.getBlock().getType();
        if (block == Material.DIRT) {
            recordRespawn(block.name(), player);
        } else if (block == Material.STONE || block == Material.COAL_ORE) {
            record(block.name(), player);
            player.giveExpLevels(1);
            player.setFoodLevel(9);
            player.setHealth(10);
            actions.add("level=" + player.getLevel());
        }
        if (block != Material.COAL_ORE) {
            return;
        }
        List<Integer> counts = new ArrayList<>();
        player.incrementStatistic(Statistic.MINE_BLOCK, block);
        counts.add(player.getStatistic(Statistic.MINE_BLOCK, block));
        for (Statistic stat : List.of(
                Statistic.MINE_BLOCK,
                Statistic.USE_ITEM,
                Statistic.BREAK_ITEM,
                Statistic.CRAFT_ITEM,
                Statistic.PICKUP,
                Statistic.DROP)) {
            Material material = stat == Statistic.MINE_BLOCK ? block : Material.DIAMOND_PICKAXE;
            counts.add(player.getStatistic(stat, material));
            player.setStatistic(stat, material, 5);
            player.incrementStatistic(stat, material, 3);
            player.decrementStatistic(stat, material);
            counts.add(player.getStatistic(stat, material));
        }
        for (Statistic stat : List.of(Statistic.KILL_ENTITY, Statistic.ENTITY_KILLED_BY)) {
            counts.add(player.getStatistic(stat, EntityType.ZOMBIE));
            player.setStatistic(stat, EntityType.ZOMBIE, 4);
            player.incrementStatistic(stat, EntityType.ZOMBIE);
            player.decrementStatistic(stat, EntityType.ZOMBIE, 2);
            counts.add(player.getStatistic(stat, EntityType.ZOMBIE));
        }
        player.incrementStatistic(Statistic.DEATHS);
        counts.add(player.getStatistic(Statistic.DEATHS));
        seen = List.copyOf(counts);
    }

    static Object result(Player player) {
        return List.of(
                seen,
                player.getStatistic(Statistic.MINE_BLOCK, Material.COAL_ORE),
                player.getStatistic(Statistic.USE_ITEM, Material.DIAMOND_PICKAXE),
                player.getStatistic(Statistic.KILL_ENTITY, EntityType.ZOMBIE));
    }
}
