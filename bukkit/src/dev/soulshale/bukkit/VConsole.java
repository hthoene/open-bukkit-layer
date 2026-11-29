// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.Abi;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;

/** The server console as a {@link ConsoleCommandSender}: messages go to the log. */
public abstract class VConsole implements ConsoleCommandSender {
    @Override
    public String getName() {
        return "CONSOLE";
    }

    @Override
    public void sendMessage(String message) {
        // Through the logging back end, as on Paper: console appenders (e.g. DiscordSRV's) see it.
        LOG.info(message.replaceAll("§.", ""));
    }

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("Minecraft");

    @Override
    public void sendMessage(String... messages) {
        for (String m : messages) {
            sendMessage(m);
        }
    }

    @Override
    public void sendMessage(Component message) {
        sendMessage(PlainTextComponentSerializer.plainText().serialize(message));
    }

    @Override
    public boolean hasPermission(String node) {
        return true;
    }

    @Override
    public boolean isOp() {
        return true;
    }

    @Override
    public boolean isPermissionSet(String name) {
        return true;
    }

    @Override
    public boolean hasPermission(org.bukkit.permissions.Permission perm) {
        return true;
    }

    @Override
    public boolean isPermissionSet(org.bukkit.permissions.Permission perm) {
        return true;
    }

    private final CommandSender.Spigot spigot = new CommandSender.Spigot() {
        @Override
        public void sendMessage(net.md_5.bungee.api.chat.BaseComponent component) {
            VConsole.this.sendMessage(Texts.bungee(component));
        }

        @Override
        public void sendMessage(net.md_5.bungee.api.chat.BaseComponent... components) {
            VConsole.this.sendMessage(Texts.bungee(components));
        }

        @Override
        public void sendMessage(java.util.UUID sender, net.md_5.bungee.api.chat.BaseComponent component) {
            VConsole.this.sendMessage(Texts.bungee(component));
        }

        @Override
        public void sendMessage(java.util.UUID sender, net.md_5.bungee.api.chat.BaseComponent... components) {
            VConsole.this.sendMessage(Texts.bungee(components));
        }
    };

    @Override
    public CommandSender.Spigot spigot() {
        return spigot;
    }
}
