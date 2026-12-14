// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.probe;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;

final class StatisticProbe implements Listener {
    private static volatile List<Integer> seen = List.of();

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Material block = event.getBlock().getType();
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
