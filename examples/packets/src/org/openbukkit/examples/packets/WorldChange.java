// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.packets;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerOptions;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * {@code /plworld} takes the player to the Nether and tells whether the respawn packet, which has a
 * listener on the server thread, passed before the new world's chunks, which have one on any thread:
 * a client that gets them the other way round reads the chunks with the old world's height.
 */
final class WorldChange {
    private WorldChange() {}

    static void run(Plugin plugin, Player player) {
        List<String> passed = new CopyOnWriteArrayList<>();
        var packets = ProtocolLibrary.getProtocolManager();
        var respawn = new PacketAdapter(plugin, ListenerPriority.NORMAL, PacketType.Play.Server.RESPAWN) {
            @Override
            public void onPacketSending(PacketEvent event) {
                passed.add("respawn on the " + (Bukkit.isPrimaryThread() ? "server" : "wrong") + " thread");
            }
        };
        var chunks =
                new PacketAdapter(PacketAdapter.params(plugin, PacketType.Play.Server.MAP_CHUNK)
                        .options(ListenerOptions.ASYNC)) {
                    @Override
                    public void onPacketSending(PacketEvent event) {
                        if (!passed.contains("chunks")) {
                            passed.add("chunks");
                        }
                    }
                };
        packets.addPacketListener(respawn);
        packets.addPacketListener(chunks);
        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () -> {
                            packets.removePacketListener(respawn);
                            packets.removePacketListener(chunks);
                            player.sendMessage("world change: " + String.join(", ", passed));
                        },
                        60);
        World nether = Bukkit.getWorlds().stream()
                .filter(w -> w.getEnvironment() == World.Environment.NETHER)
                .findFirst()
                .orElseThrow();
        player.teleport(new Location(nether, 0.5, 120, 0.5));
    }
}
