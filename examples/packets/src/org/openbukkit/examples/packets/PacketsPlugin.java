// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.packets;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * ProtocolLib as plugins use it: a listener on incoming chat that drops messages with "secret"
 * and tells the sender, a listener on outgoing system messages that drops those with "hidden",
 * {@code /plsend} that sends a title packet it built itself and {@code /pltypes} that names the
 * packet types ProtocolLib knows but cannot find on this server.
 */
public final class PacketsPlugin extends JavaPlugin {
    private ProtocolManager packets;

    @Override
    public void onEnable() {
        packets = ProtocolLibrary.getProtocolManager();
        packets.addPacketListener(new PacketAdapter(this, ListenerPriority.NORMAL, PacketType.Play.Client.CHAT) {
            @Override
            public void onPacketReceiving(PacketEvent event) {
                String message = event.getPacket().getStrings().read(0);
                if (message.contains("secret")) {
                    event.setCancelled(true);
                    event.getPlayer().sendMessage("ProtocolLib dropped your message: " + message);
                }
            }
        });
        packets.addPacketListener(new PacketAdapter(this, ListenerPriority.NORMAL, PacketType.Play.Server.SYSTEM_CHAT) {
            @Override
            public void onPacketSending(PacketEvent event) {
                WrappedChatComponent text =
                        event.getPacket().getChatComponents().readSafely(0);
                if (text != null && text.getJson().contains("hidden")) {
                    event.setCancelled(true);
                }
            }
        });
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("pltypes")) {
            java.util.List<String> unresolved = new java.util.ArrayList<>();
            for (PacketType type : PacketType.values()) {
                if (!type.isSupported()) {
                    unresolved.add(
                            type.getProtocol().name() + "/" + type.getSender().name() + "/" + type.name());
                }
            }
            java.util.Collections.sort(unresolved);
            sender.sendMessage("unresolved packet types (" + unresolved.size() + "): " + String.join(", ", unresolved));
            return true;
        }
        if (!(sender instanceof Player player)) {
            return false;
        }
        PacketContainer title = packets.createPacket(PacketType.Play.Server.SET_TITLE_TEXT);
        title.getChatComponents().write(0, WrappedChatComponent.fromText("Title from ProtocolLib"));
        packets.sendServerPacket(player, title);
        return true;
    }
}
