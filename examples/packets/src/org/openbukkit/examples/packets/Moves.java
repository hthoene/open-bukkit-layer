// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.packets;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.events.PacketPostListener;
import com.comphenix.protocol.events.ScheduledPacket;
import com.comphenix.protocol.wrappers.BukkitConverters;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedPositionMoveRotation;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * What ProtocolLib has since 5.5, told in chat lines so that a run on Paper can be compared. Without
 * {@code WrappedVecDelta} and {@code WrappedPositionPath}: ProtocolLib 5.5.0 b777 cannot make them on
 * Minecraft 26.4.
 */
final class Moves {
    private Moves() {}

    static void tell(Plugin plugin, ProtocolManager packets, Player player) {
        say(player, "position", () -> {
            PacketContainer teleport = packets.createPacket(PacketType.Play.Server.ENTITY_TELEPORT);
            teleport.getPositionMoveRotation()
                    .write(0, WrappedPositionMoveRotation.create(new Vector(1, 2, 3), new Vector(0, 1, 0), 90, 45));
            WrappedPositionMoveRotation at = teleport.getPositionMoveRotation().read(0);
            at.setPosition(new Vector(7, 8, 9));
            return at.getPosition() + " " + at.getDeltaMovement() + " " + at.getYRot();
        });
        say(player, "damage from", () -> {
            PacketContainer damage = packets.createPacket(PacketType.Play.Server.DAMAGE_EVENT);
            damage.getOptionals(BukkitConverters.getVectorConverter()).write(0, Optional.of(new Vector(1, 2, 3)));
            return damage.getOptionals(BukkitConverters.getVectorConverter()).read(0);
        });
        PacketContainer dig = packets.createPacket(PacketType.Play.Client.BLOCK_DIG);
        dig.getPlayerDigTypes().write(0, EnumWrappers.PlayerDigType.SWAP_HELD_ITEMS);
        say(player, "dig", () -> dig.getPlayerDigTypes().read(0));
        after(plugin, packets, player);
    }

    private static void say(Player player, String what, Callable<?> value) {
        String text;
        try {
            text = String.valueOf(value.call());
        } catch (Exception e) {
            text = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        player.sendMessage(what + " = " + text);
    }

    /** A packet of ours whose listener has one packet sent after it and hears when it went out. */
    private static void after(Plugin plugin, ProtocolManager packets, Player player) {
        AtomicReference<String> seen = new AtomicReference<>("nothing");
        PacketAdapter listener =
                new PacketAdapter(plugin, ListenerPriority.NORMAL, PacketType.Play.Server.SET_ACTION_BAR_TEXT) {
                    @Override
                    public void onPacketSending(PacketEvent event) {
                        if (event.getNetworkMarker().getPostListeners().isEmpty()) {
                            PacketContainer next = packets.createPacket(PacketType.Play.Server.SET_TITLE_TEXT);
                            next.getChatComponents().write(0, WrappedChatComponent.fromText("After the action bar"));
                            event.schedule(ScheduledPacket.fromSilent(next, event.getPlayer()));
                            event.getNetworkMarker().addPostListener(new PacketPostListener() {
                                @Override
                                public Plugin getPlugin() {
                                    return plugin;
                                }

                                @Override
                                public void onPostEvent(PacketEvent sent) {
                                    seen.set(sent.getPacketType().name());
                                }
                            });
                        }
                    }
                };
        packets.addPacketListener(listener);
        PacketContainer bar = packets.createPacket(PacketType.Play.Server.SET_ACTION_BAR_TEXT);
        bar.getChatComponents().write(0, WrappedChatComponent.fromText("Action bar"));
        packets.sendServerPacket(player, bar);
        plugin.getServer()
                .getScheduler()
                .runTaskLater(
                        plugin,
                        () -> {
                            packets.removePacketListener(listener);
                            player.sendMessage("sent = " + seen.get());
                        },
                        10);
    }
}
