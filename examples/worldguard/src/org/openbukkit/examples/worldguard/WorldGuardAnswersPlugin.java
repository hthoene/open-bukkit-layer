// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.worldguard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Test plugin of scripts/worldguard-test.sh: logs WorldGuard's own answer ({@code worldguard <key>
 * <0|1>}, whether it leaves the event of an action alone) and has the native plugin ask the server's
 * protection contract about the same action ({@code bridge <key> <0|1>}).
 */
public final class WorldGuardAnswersPlugin extends JavaPlugin {
    private static final int BREAK = 2;
    private static final int DAMAGE = 4;

    /** The regions of scripts/worldguard_test.py and a block column in each. */
    private static final Map<String, Integer> REGIONS = new LinkedHashMap<>();

    static {
        REGIONS.put("none", 4);
        REGIONS.put("member", 24);
        REGIONS.put("foreign", 44);
        REGIONS.put("allow", 64);
        REGIONS.put("deny", 84);
    }

    /** Whether the native plugin is there to ask. */
    private boolean bridge;

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Player attacker = Bukkit.getPlayerExact(args[1]);
        Player target = Bukkit.getPlayerExact(args[2]);
        World world = Bukkit.getWorlds().get(0);
        bridge = args.length > 3;
        List<Runnable> steps = new ArrayList<>();
        for (var from : REGIONS.entrySet()) {
            for (var to : REGIONS.entrySet()) {
                steps.add(() -> {
                    attacker.teleport(new Location(world, from.getValue() + 0.5, -60, 4.5));
                    target.teleport(new Location(world, to.getValue() + 0.5, -60, 5.5));
                });
                steps.add(() -> hit(args[0] + "/pvp/" + from.getKey() + "/" + to.getKey(), attacker, target));
            }
            steps.add(() -> {
                Block block = world.getBlockAt(from.getValue(), -61, 4);
                var event = new BlockBreakEvent(block, attacker);
                answer(args[0] + "/break/" + from.getKey(), event, BREAK, attacker, block, null);
                hit(args[0] + "/self/" + from.getKey(), attacker, attacker);
            });
        }
        steps.add(() -> getLogger().info("done: " + args[0]));
        // The contract answers with the positions of the last tick: each question two ticks after the teleport.
        for (int i = 0; i < steps.size(); i++) {
            getServer().getScheduler().runTaskLater(this, steps.get(i), 2L * i + 1);
        }
        return true;
    }

    private void hit(String key, Player attacker, Player target) {
        DamageSource source = DamageSource.builder(DamageType.PLAYER_ATTACK)
                .withCausingEntity(attacker)
                .withDirectEntity(attacker)
                .build();
        var event = new EntityDamageByEntityEvent(
                attacker, target, EntityDamageEvent.DamageCause.ENTITY_ATTACK, source, 1.0);
        answer(key, event, DAMAGE, attacker, target.getLocation().getBlock(), target);
    }

    private <E extends Event & Cancellable> void answer(
            String key, E event, int action, Player player, Block at, Player target) {
        getServer().getPluginManager().callEvent(event);
        getLogger().info("worldguard " + key + " " + (event.isCancelled() ? 0 : 1));
        if (bridge) {
            getServer()
                    .dispatchCommand(
                            getServer().getConsoleSender(),
                            "protectionask " + key + " " + action + " " + at.getX() + " " + at.getY() + " " + at.getZ()
                                    + " " + hex(player) + " " + (target == null ? "0" : hex(target)));
        }
    }

    private static String hex(Player player) {
        return player.getUniqueId().toString().replace("-", "");
    }
}
